package com.example.dz.data.sync

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.data.local.CollectionLocalDataSource
import com.example.dz.data.local.LibraryLocalDataSource
import com.example.dz.data.local.LocalDataSource
import com.example.dz.data.remote.api.ReadingDataApi
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Collection
import com.example.dz.domain.model.LibraryBook
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Persistent per-account outbox and cache. Only pending edits are uploaded, never an entire stale
 * device snapshot. Mutations are saved before any network work; cancelled/failed requests remain
 * pending. The server's present contract resolves concurrent edits by last successful upload.
 * The mutex also guards auth session changes so a queued write cannot use another user's token.
 * A pass holds it for as long as the server takes, so [saved] reads past it under [rewriting].
 */
class ReadingDataSync(
    private val api: ReadingDataApi,
    private val local: LocalDataSource,
    private val library: LibraryLocalDataSource,
    private val collections: CollectionLocalDataSource,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /** Where the database work runs. Tests pass their own, with [remote], to control time. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Where the server's answers are read; see [runRemote]. */
    private val remote: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = ::currentEpochMillis,
) {
    private val mutex = Mutex()

    /**
     * Held while the working cache is emptied and refilled: by a pass taking the server's copy,
     * and by a change of account. That takes milliseconds and never waits on the network, so
     * [saved] can wait for it where it cannot wait for [mutex]. Always taken inside [mutex],
     * never the other way round.
     */
    private val rewriting = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private var scheduled: Job? = null
    private var lastSuccessUser: String? = null
    private var lastSuccessAt = 0L

    /** An edit has been saved here and no pass has succeeded since. */
    private var unsentEdits = false

    /** Passes in a row that reached for the server and failed; they space out [keepInStep]'s retries. */
    private var failedPasses = 0
    private var lastFailedAt = 0L

    suspend fun <T> sessionChange(block: suspend () -> T): T = mutex.withLock {
        withContext(io) {
            // Claim legacy data before logout/login changes the identity used to label it.
            local.getUserId()?.let { prepare(it) }
            val result = block()
            local.getUserId()?.let { prepare(it) }
            // Another account's failures say nothing about this one's connection.
            failedPasses = 0
            result
        }
    }

    private fun key(user: String) = "reading_sync_account_$user"
    private fun read(user: String): SyncState = local.getSetting(key(user)).let {
        if (it.isEmpty()) SyncState() else json.decodeFromString<SyncState>(it)
    }
    private fun save(user: String, state: SyncState) = local.saveSetting(key(user), json.encodeToString(state))

    /** SQLite is the active account's working cache; snapshots/outboxes survive account switches. */
    private suspend fun prepare(user: String): SyncState = rewriting.withLock {
        val owner = local.getSetting(OWNER)
        if (owner == user) return@withLock read(user)
        if (owner.isNotEmpty()) {
            save(owner, snapshot(read(owner)))
            library.removeAll()
            collections.deleteAll()
        }
        var state = read(user)
        if (owner.isEmpty() && !state.adopted) {
            // One-time adoption of pre-sync data. Existing server copies win during migration.
            state = snapshot(state).let {
                it.copy(adopted = true, newBooks = it.books.map { b -> b.book.id }.toSet(),
                    newCollections = it.collections.map { c -> c.id }.toSet())
            }
            local.saveSetting("reading_sync_legacy_owner", user)
        } else {
            restore(state)
            state = state.copy(adopted = true)
        }
        save(user, state)
        local.saveSetting(OWNER, user)
        state
    }

    private fun snapshot(state: SyncState) = state.copy(
        books = library.getLibraryBooks(), collections = collections.getCollections(),
        downloads = library.getLibraryBooks().mapNotNull { entry ->
            library.getDownloadPath(entry.book.id)?.let { entry.book.id to it }
        }.toMap(),
    )

    private fun restore(state: SyncState) {
        library.removeAll()
        collections.deleteAll()
        state.books.forEachIndexed { index, entry ->
            library.upsert(entry, (state.books.size - index).toLong())
            state.downloads[entry.book.id]?.let { library.setDownload(entry.book.id, true, it) }
        }
        state.collections.forEachIndexed { index, entry ->
            collections.create(entry, (state.collections.size - index).toLong())
        }
    }

    suspend fun <T> cached(block: suspend () -> T): AppResult<T> = mutex.withLock {
        withContext(io) {
            val user = local.getUserId() ?: return@withContext AppResult.Error(AppError.Unauthorized)
            prepare(user)
            AppResult.Success(block())
        }
    }

    /**
     * What [cached] reads, without waiting for a pass that is still waiting on the server.
     *
     * [cached] queues behind every pass, and each pass can wait up to 8 s for the server. With
     * the server asleep, Home's Keep going card waited behind three passes in a row, 23 s, for a
     * book this device already had. This reads what is here now. It waits only while
     * [rewriting] is held. Until the cache belongs to the signed-in account, it falls back to
     * [cached], which settles that first.
     */
    suspend fun <T> saved(block: suspend () -> T): AppResult<T> =
        rewriting.withLock {
            withContext<AppResult<T>?>(io) {
                val user = local.getUserId() ?: return@withContext AppResult.Error(AppError.Unauthorized)
                if (local.getSetting(OWNER) == user) AppResult.Success(block()) else null
            }
        } ?: cached(block)

    suspend fun add(book: Book): AppResult<Unit> = mutate { state ->
        if (library.getLibraryBook(book.id) != null) state else {
            library.upsert(LibraryBook(book), currentEpochMillis())
            state.copy(newBooks = state.newBooks + book.id)
        }
    }

    suspend fun progress(bookId: String, percent: Int): AppResult<Unit> = mutate { state ->
        if (library.getLibraryBook(bookId) == null) state else {
            library.updateProgress(bookId, percent.coerceIn(0, 100), readAt = now())
            state.copy(progress = state.progress + (bookId to percent.coerceIn(0, 100)))
        }
    }

    // Uuid is stable from Kotlin 2.4, which the build uses. Android Studio's Kotlin plugin still
    // checks the code as an older Kotlin, where it needs this opt-in, and shows an error without it.
    @OptIn(ExperimentalUuidApi::class)
    suspend fun create(title: String): AppResult<Collection> {
        val collection = Collection(Uuid.random().toString(), title.trim())
        return when (val result = put(collection)) {
            is AppResult.Success -> AppResult.Success(collection)
            is AppResult.Error -> result
        }
    }

    suspend fun put(collection: Collection): AppResult<Unit> = mutate { state ->
        if (collections.getCollection(collection.id) == null) collections.create(collection, currentEpochMillis())
        else collections.update(collection)
        state.copy(dirtyCollections = state.dirtyCollections + collection.id,
            deletedCollections = state.deletedCollections - collection.id)
    }

    suspend fun delete(id: String): AppResult<Unit> = mutate { state ->
        collections.delete(id)
        state.copy(dirtyCollections = state.dirtyCollections - id, newCollections = state.newCollections - id,
            deletedCollections = state.deletedCollections + id)
    }

    private suspend fun mutate(edit: (SyncState) -> SyncState): AppResult<Unit> {
        val result = mutex.withLock {
            withContext(io) {
                val user = local.getUserId() ?: return@withContext AppResult.Error(AppError.Unauthorized)
                unsentEdits = true
                val state = edit(prepare(user))
                save(user, snapshot(state))
                AppResult.Success(Unit)
            }
        }
        if (result is AppResult.Success) requestSync()
        return result
    }

    fun requestSync() {
        // Coalesce page turns. If this pass fails, keepInStep retries it.
        if (scheduled?.isActive == true) return
        scheduled = scope.launch { delay(500.milliseconds); syncNow() }
    }

    /**
     * Keeps this device in step with the server for as long as it runs. The app runs it while it
     * is in front and cancels it when the app goes to the background.
     *
     * It syncs once on coming forward. After that a pass runs only when [isDue] has a reason for
     * one. Edits send themselves (see [requestSync]), and every screen that shows the shelves
     * fetches them as it opens. So this pass is a safety net: it retries an upload that failed,
     * and every [REFRESH_MILLIS] it picks up changes made on another device. It used to fetch
     * the whole library and every collection each 30 seconds, nothing changed or not: about 240
     * requests an hour from a phone left open on one screen. Between passes it only looks at
     * the clock.
     */
    suspend fun keepInStep(): Nothing {
        syncNow(force = false)
        while (true) {
            delay(CHECK_MILLIS.milliseconds)
            pass { user -> isDue(user) }
        }
    }

    /**
     * Why [keepInStep] would reach for the server, if at all. After a failed pass the wait
     * starts at [RETRY_FIRST_MILLIS] and doubles each time, up to [REFRESH_MILLIS]. A phone
     * that is offline, or a server that is down, then gets a few tries an hour instead of 120.
     */
    private fun isDue(user: String): Boolean {
        val now = now()
        return when {
            failedPasses > 0 -> now - lastFailedAt >= retryDelay(failedPasses)
            unsentEdits || lastSuccessUser != user -> true
            else -> now - lastSuccessAt >= REFRESH_MILLIS
        }
    }

    private fun retryDelay(failures: Int): Long =
        (RETRY_FIRST_MILLIS shl (failures - 1).coerceAtMost(10)).coerceAtMost(REFRESH_MILLIS)

    suspend fun syncNow(force: Boolean = true): AppResult<Unit> =
        pass { user -> force || unsentEdits || lastSuccessUser != user || now() - lastSuccessAt >= 2_000 }
            ?: AppResult.Success(Unit)

    /**
     * One exchange with the server: send what is waiting, then take its copy. Returns null, and
     * sends nothing, when [wanted] says there is no reason to.
     */
    private suspend fun pass(wanted: (user: String) -> Boolean): AppResult<Unit>? = mutex.withLock {
        withContext(io) {
            val user = local.getUserId() ?: return@withContext AppResult.Error(AppError.Unauthorized)
            if (!local.isEmailVerified()) return@withContext AppResult.Error(AppError.Unauthorized)
            if (!wanted(user)) return@withContext null
            var state = snapshot(prepare(user))
            // Downloads can insert shelf rows directly. Discover those without re-uploading
            // previously synchronized rows removed on another device.
            state = state.copy(newBooks = state.newBooks +
                (state.books.map { it.book.id }.toSet() - state.knownBooks))
            save(user, state)
            withTimeoutOrNull(8_000.milliseconds) {
                runRemote(remote) {
                    val remoteBooks = api.library().associateBy { it.book.id }.toMutableMap()
                    for (id in state.newBooks) {
                        val entry = state.books.firstOrNull { it.book.id == id } ?: continue
                        if (id !in remoteBooks) {
                            api.saveBook(entry)
                            remoteBooks[id] = entry.copy(isDownloaded = false)
                        }
                        state = state.copy(newBooks = state.newBooks - id, knownBooks = state.knownBooks + id)
                        save(user, state)
                    }
                    // The server stamps each book read as its update arrives. Sent oldest read
                    // first, books read offline keep their order there, and the last one read
                    // stays Keep going on every device.
                    val waiting = state.progress.entries.sortedBy { (id, _) ->
                        state.books.firstOrNull { it.book.id == id }?.lastReadAt ?: 0L
                    }
                    for ((id, percent) in waiting) {
                        val entry = state.books.firstOrNull { it.book.id == id } ?: continue
                        if (id !in remoteBooks) api.saveBook(entry)
                        remoteBooks[id] = api.progress(id, percent)
                        state = state.copy(progress = state.progress - id)
                        save(user, state)
                    }
                    val merged = remoteBooks.values.map { remote ->
                        val cached = state.books.firstOrNull { it.book.id == remote.book.id }
                        remote.copy(isDownloaded = cached?.isDownloaded ?: false,
                            book = remote.book.copy(pageCount = cached?.book?.pageCount))
                    }
                    state = state.copy(books = merged, knownBooks = remoteBooks.keys,
                        downloads = state.downloads.filterKeys { it in remoteBooks })
                    save(user, state)
                    rewriting.withLock { restore(state) }

                    val remoteCollections = api.collections().associateBy { it.id }.toMutableMap()
                    for (id in state.deletedCollections) {
                        api.deleteCollection(id)
                        remoteCollections.remove(id)
                        state = state.copy(deletedCollections = state.deletedCollections - id)
                        save(user, state)
                    }
                    for (id in state.newCollections + state.dirtyCollections) {
                        val entry = state.collections.firstOrNull { it.id == id } ?: continue
                        if (id in state.dirtyCollections || id !in remoteCollections) {
                            api.saveCollection(entry)
                            remoteCollections[id] = entry
                        }
                        state = state.copy(newCollections = state.newCollections - id,
                            dirtyCollections = state.dirtyCollections - id)
                        save(user, state)
                    }
                    state = state.copy(collections = remoteCollections.values.map { remote ->
                        val cached = state.collections.firstOrNull { it.id == remote.id }
                        // These two fields aren't part of the current server contract.
                        remote.copy(colorIndex = cached?.colorIndex ?: 0, isShared = cached?.isShared ?: false)
                    })
                    save(user, state)
                    rewriting.withLock { restore(state) }
                }
            }.let { result ->
                if (result is AppResult.Success) {
                    lastSuccessUser = user
                    lastSuccessAt = now()
                    unsentEdits = false
                    failedPasses = 0
                } else {
                    failedPasses++
                    lastFailedAt = now()
                }
                result ?: AppResult.Error(AppError.Timeout)
            }
        }
    }

    companion object {
        const val OWNER = "reading_sync_owner"

        /** How often [keepInStep] looks at the clock. Looking costs nothing; a pass is two requests. */
        const val CHECK_MILLIS = 30_000L

        /** How long [keepInStep] goes without a pass while nothing is waiting to be sent. */
        const val REFRESH_MILLIS = 5 * 60_000L

        /** The first retry after a failed pass; each failure in a row doubles it. */
        const val RETRY_FIRST_MILLIS = 30_000L
    }
}

@Serializable
private data class SyncState(
    val adopted: Boolean = false,
    val books: List<LibraryBook> = emptyList(),
    val collections: List<Collection> = emptyList(),
    val downloads: Map<String, String> = emptyMap(),
    val knownBooks: Set<String> = emptySet(),
    val newBooks: Set<String> = emptySet(),
    val progress: Map<String, Int> = emptyMap(),
    val newCollections: Set<String> = emptySet(),
    val dirtyCollections: Set<String> = emptySet(),
    val deletedCollections: Set<String> = emptySet(),
)
