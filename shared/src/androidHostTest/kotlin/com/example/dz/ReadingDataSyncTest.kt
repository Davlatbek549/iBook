package com.example.dz

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.example.dz.core.result.AppResult
import com.example.dz.data.local.*
import com.example.dz.data.remote.api.ReadingDataApi
import com.example.dz.data.repository.LocalReadingPositionRepository
import com.example.dz.data.repository.SyncedLibraryRepository
import com.example.dz.data.sync.ReadingDataSync
import com.example.dz.database.DzDatabase
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Collection
import com.example.dz.domain.model.LibraryBook
import com.example.dz.core.time.currentEpochMillis
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.*
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ReadingDataSyncTest {
    private class Server {
        val books = mutableMapOf<String, MutableMap<String, LibraryBook>>()
        val shelves = mutableMapOf<String, MutableMap<String, Collection>>()
        var online = true
        var loseNextSaveResponse = false
        /** When each library fetch was tried, by [clock]: one per sync pass, answered or not. */
        val fetches = mutableListOf<Long>()
        var clock: () -> Long = { 0L }
        fun api(local: LocalDataSource) = object : ReadingDataApi {
            fun user(): String { check(online) { "Offline" }; return requireNotNull(local.getUserId()) }
            override suspend fun library(): List<LibraryBook> {
                fetches += clock()
                return books.getOrPut(user()) { mutableMapOf() }.values.toList()
            }
            override suspend fun saveBook(book: LibraryBook) {
                books.getOrPut(user()) { mutableMapOf() }[book.book.id] = book.copy(isDownloaded = false)
                if (loseNextSaveResponse) { loseNextSaveResponse = false; error("Response lost") }
            }
            // Like dz-server, every progress update stamps the book read, by the server's clock.
            override suspend fun progress(bookId: String, percent: Int): LibraryBook {
                val shelf = books.getOrPut(user()) { mutableMapOf() }
                return shelf.getValue(bookId).copy(progressPercent = percent, lastReadAt = clock())
                    .also { shelf[bookId] = it }
            }
            override suspend fun collections() = shelves.getOrPut(user()) { mutableMapOf() }.values.toList()
            override suspend fun saveCollection(collection: Collection) {
                shelves.getOrPut(user()) { mutableMapOf() }[collection.id] = collection.copy(colorIndex = 0, isShared = false)
            }
            override suspend fun deleteCollection(id: String) { shelves.getOrPut(user()) { mutableMapOf() }.remove(id) }
        }
    }
    private class Device(
        val server: Server,
        val io: CoroutineDispatcher = Dispatchers.IO,
        val remote: CoroutineDispatcher = Dispatchers.Default,
        val now: () -> Long = ::currentEpochMillis,
    ) : AutoCloseable {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val database = DzDatabase(driver).also { DzDatabase.Schema.create(driver) }
        val local = LocalDataSourceImpl(MapSettings())
        val library = LibraryLocalDataSource(database)
        val collections = CollectionLocalDataSource(database)
        // Explicit sync calls make the tests deterministic and simulate process restarts. It also
        // means an edit's own upload never runs, the way one is lost when the app is killed.
        val scope = CoroutineScope(Job().apply { cancel() })
        var sync = ReadingDataSync(server.api(local), local, library, collections, scope, io, remote, now)
        init { login("alice") }
        fun login(id: String) = local.saveUserSession(id, id, "$id@example.com", "token-$id", "refresh", true)
        fun restart() { sync = ReadingDataSync(server.api(local), local, library, collections, scope, io, remote, now) }
        override fun close() { scope.cancel(); driver.close() }
    }

    /** A device whose clock is the test's virtual one, so hours of sync pass in an instant. */
    private fun TestScope.deviceOnTestClock(server: Server): Device {
        server.clock = { testScheduler.currentTime }
        val onClock = StandardTestDispatcher(testScheduler)
        return Device(server, onClock, onClock) { testScheduler.currentTime }
    }

    private fun minutes(vararg at: Double) = at.map { (it * 60_000).toLong() }
    private val book = Book("gutenberg-1", "A book", isFree = true, textUrl = "https://example.com/book.txt")

    @Test fun twoDevicesShareLibraryProgressAndCollections() = runBlocking {
        val server = Server()
        Device(server).use { a -> Device(server).use { b ->
            assertIs<AppResult.Success<Unit>>(a.sync.add(book))
            a.sync.progress(book.id, 42)
            val collection = (a.sync.create("Favorites") as AppResult.Success).data.copy(books = listOf(book))
            a.sync.put(collection)
            assertIs<AppResult.Success<Unit>>(a.sync.syncNow())
            assertIs<AppResult.Success<Unit>>(b.sync.syncNow())
            assertEquals(42, b.library.getLibraryBook(book.id)?.progressPercent)
            assertEquals(listOf(book.id), b.collections.getCollection(collection.id)?.books?.map { it.id })
            b.sync.progress(book.id, 58)
            b.sync.syncNow(); a.sync.syncNow()
            assertEquals(58, a.library.getLibraryBook(book.id)?.progressPercent)
            val reader = LocalReadingPositionRepository(a.local, SyncedLibraryRepository(a.sync, a.library))
            assertEquals(5800, reader.resumeOffset(book.id, 10_000))
        } }
    }

    @Test fun offlineEditsSurviveRestartAndDeletionDoesNotResurrect() = runBlocking {
        val server = Server()
        Device(server).use { a -> Device(server).use { b ->
            a.sync.add(book)
            val collection = (a.sync.create("Travel") as AppResult.Success).data
            a.sync.syncNow(); b.sync.syncNow()
            server.online = false
            a.sync.progress(book.id, 61)
            a.sync.delete(collection.id)
            assertIs<AppResult.Error>(a.sync.syncNow())
            a.restart()
            assertEquals(61, a.library.getLibraryBook(book.id)?.progressPercent)
            server.online = true
            a.sync.syncNow(); b.sync.syncNow(); b.sync.syncNow()
            assertEquals(61, b.library.getLibraryBook(book.id)?.progressPercent)
            assertNull(b.collections.getCollection(collection.id))
            assertTrue(server.shelves.getValue("alice").isEmpty())
        } }
    }

    @Test fun staleDeviceDoesNotOverwriteProgressOrRecreateRemovedBook() = runBlocking {
        val server = Server()
        Device(server).use { a -> Device(server).use { b ->
            a.sync.add(book); a.sync.progress(book.id, 10); a.sync.syncNow(); b.sync.syncNow()
            a.sync.progress(book.id, 70); a.sync.syncNow(); b.sync.syncNow()
            assertEquals(70, server.books.getValue("alice").getValue(book.id).progressPercent)
            server.books.getValue("alice").remove(book.id)
            b.sync.syncNow(); b.sync.syncNow()
            assertTrue(server.books.getValue("alice").isEmpty())
            assertNull(b.library.getLibraryBook(book.id))
        } }
    }

    @Test fun downloadPathSurvivesSyncButNeverTransfersToSecondDevice() = runBlocking {
        val server = Server()
        Device(server).use { a -> Device(server).use { b ->
            a.sync.add(book)
            a.library.setDownload(book.id, true, "/local/book.txt")
            a.sync.syncNow(); a.sync.syncNow(); b.sync.syncNow()
            assertEquals("/local/book.txt", a.library.getDownloadPath(book.id))
            assertTrue(a.library.getLibraryBook(book.id)!!.isDownloaded)
            assertFalse(b.library.getLibraryBook(book.id)!!.isDownloaded)
            assertNull(b.library.getDownloadPath(book.id))
        } }
    }

    @Test fun switchingAccountsKeepsOfflineOutboxesSeparate() = runBlocking {
        val server = Server()
        Device(server).use { a ->
            server.online = false
            a.sync.add(book); a.sync.progress(book.id, 37)
            a.sync.sessionChange { a.login("bob") }
            assertTrue(a.library.getLibraryBooks().isEmpty())
            server.online = true
            a.sync.syncNow()
            assertTrue(server.books.getValue("bob").isEmpty())
            a.sync.sessionChange { a.login("alice") }
            assertEquals(37, a.library.getLibraryBook(book.id)?.progressPercent)
            a.sync.syncNow()
            assertEquals(37, server.books.getValue("alice").getValue(book.id).progressPercent)
        }
    }

    @Test fun lostResponseCanBeRetriedWithoutDuplicateCollectionOrProgressLoss() = runBlocking {
        val server = Server()
        Device(server).use { a ->
            a.sync.add(book); a.sync.progress(book.id, 29)
            server.loseNextSaveResponse = true
            assertIs<AppResult.Error>(a.sync.syncNow())
            a.restart()
            assertIs<AppResult.Success<Unit>>(a.sync.syncNow())
            assertEquals(1, server.books.getValue("alice").size)
            assertEquals(29, server.books.getValue("alice").getValue(book.id).progressPercent)
        }
    }

    @Test fun legacyDataUploadsOnceAndExistingCloudProgressWins() = runBlocking {
        val server = Server()
        Device(server).use { a ->
            a.library.upsert(LibraryBook(book, progressPercent = 12), 1)
            a.collections.create(Collection("legacy", "Existing shelf", books = listOf(book)), 1)
            server.books["alice"] = mutableMapOf(book.id to LibraryBook(book, progressPercent = 75))
            a.sync.syncNow()
            assertEquals(75, a.library.getLibraryBook(book.id)?.progressPercent)
            assertEquals("Existing shelf", server.shelves.getValue("alice")["legacy"]?.title)
        }
    }

    @Test fun sameCollectionTitleOnTwoDevicesHasDifferentIds() = runBlocking {
        val server = Server()
        Device(server).use { a -> Device(server).use { b ->
            val first = (a.sync.create("Favorites") as AppResult.Success).data
            val second = (b.sync.create("Favorites") as AppResult.Success).data
            assertNotEquals(first.id, second.id)
            a.sync.syncNow(); b.sync.syncNow(); a.sync.syncNow()
            assertEquals(2, a.collections.getCollections().size)
        } }
    }
    @Test fun cancellationRetainsPendingWritesForRetry() = runBlocking {
        val server = Server()
        Device(server).use { device ->
            device.sync.add(book)
            val delegate = server.api(device.local)
            val entered = CompletableDeferred<Unit>()
            val blocked = object : ReadingDataApi by delegate {
                override suspend fun saveBook(book: LibraryBook) {
                    entered.complete(Unit)
                    awaitCancellation()
                }
            }
            val interrupted = ReadingDataSync(blocked, device.local, device.library, device.collections, device.scope)
            val job = launch { interrupted.syncNow() }
            entered.await()
            job.cancelAndJoin()
            device.restart()
            assertIs<AppResult.Success<Unit>>(device.sync.syncNow())
            assertEquals(book.id, server.books.getValue("alice").values.single().book.id)
        }
    }

    /** A clock that moves on a minute each time it is read, so no two reads tie. */
    private fun ticking(startMinutes: Long): () -> Long {
        var minute = startMinutes
        return { minute++ * 60_000 }
    }

    private val otherBook = Book("gutenberg-2", "Another book", isFree = true, textUrl = "https://example.com/two.txt")

    @Test fun keepGoingIsTheBookReadLastNotTheBookAddedLast() = runBlocking {
        val server = Server().apply { clock = ticking(1_000) }
        Device(server, now = ticking(0)).use { a -> Device(server).use { b ->
            a.sync.add(book); a.sync.add(otherBook)
            a.sync.progress(otherBook.id, 10)
            a.sync.progress(book.id, 20)
            val shelf = SyncedLibraryRepository(a.sync, a.library)
            assertEquals(book.id, (shelf.getSavedContinueReading() as AppResult.Success).data?.book?.id,
                "before any sync, by this phone's clock")

            a.sync.syncNow()
            assertEquals(book.id, a.library.getContinueReading()?.book?.id, "after the sync, by the server's")
            b.sync.syncNow()
            assertEquals(book.id, b.library.getContinueReading()?.book?.id, "and on the other phone")

            b.sync.progress(otherBook.id, 11)
            b.sync.syncNow(); a.sync.syncNow()
            assertEquals(otherBook.id, a.library.getContinueReading()?.book?.id, "read last on the other phone")
        } }
    }

    @Test fun booksReadOfflineReachTheServerInTheOrderTheyWereRead() = runBlocking {
        val server = Server().apply { clock = ticking(1_000) }
        Device(server, now = ticking(0)).use { a -> Device(server).use { b ->
            a.sync.add(book); a.sync.add(otherBook); a.sync.syncNow()
            server.online = false
            // The other book is waiting to be sent first, but the first book is read after it,
            // and then the other book again.
            a.sync.progress(otherBook.id, 5)
            a.sync.progress(book.id, 30)
            a.sync.progress(otherBook.id, 6)
            server.online = true
            a.sync.syncNow(); b.sync.syncNow()
            assertEquals(otherBook.id, b.library.getContinueReading()?.book?.id)
            assertEquals(6, b.library.getContinueReading()?.progressPercent)
        } }
    }

    @Test fun theSavedShelfAnswersWhileAPassWaitsOnAServerThatHasNotWokenUp() = runBlocking {
        val server = Server()
        Device(server).use { device ->
            device.sync.add(book); device.sync.progress(book.id, 40)
            val asked = CompletableDeferred<Unit>()
            val asleep = object : ReadingDataApi by server.api(device.local) {
                override suspend fun library(): List<LibraryBook> {
                    asked.complete(Unit)
                    awaitCancellation()
                }
            }
            val sync = ReadingDataSync(asleep, device.local, device.library, device.collections, device.scope)
            val shelf = SyncedLibraryRepository(sync, device.library)
            val pass = launch { sync.syncNow() }
            asked.await()

            assertNull(withTimeoutOrNull(300) { shelf.getContinueReading() }, "the full read waits on the pass")
            val saved = withTimeout(2_000) { shelf.getSavedContinueReading() }
            assertEquals(40, (saved as AppResult.Success).data?.progressPercent)
            val books = withTimeout(2_000) { shelf.getSavedLibraryBooks() }
            assertEquals(listOf(book.id), (books as AppResult.Success).data.map { it.book.id })
            pass.cancelAndJoin()
        }
    }

    @Test fun theSavedShelfIsNeverTheAccountSignedInBefore() = runBlocking {
        val server = Server()
        Device(server).use { device ->
            device.sync.add(book)
            // Bob is signed in, and the cache has not been handed over to him yet.
            device.login("bob")
            val saved = SyncedLibraryRepository(device.sync, device.library).getSavedLibraryBooks()
            assertEquals(emptyList(), (saved as AppResult.Success).data)
        }
    }

    @Test fun deletingOneAccountDoesNotEraseAnotherAccountsPendingWork() = runBlocking {
        val server = Server()
        Device(server).use { device ->
            device.sync.add(book)
            device.sync.sessionChange { device.login("bob") }
            device.local.clearSession()
            device.library.removeAll()
            device.collections.deleteAll()
            device.local.clearUserData()
            device.login("alice")
            device.sync.syncNow()
            assertEquals(book.id, server.books.getValue("alice").values.single().book.id)
        }
    }

    @Test fun leftOpenForAnHourItFetchesEveryFiveMinutesNotEveryThirtySeconds() = runTest {
        val server = Server()
        deviceOnTestClock(server).use { device ->
            val loop = backgroundScope.launch { device.sync.keepInStep() }
            advanceTimeBy(60 * 60_000L)
            // Once on coming forward, then every five minutes: 12 in the hour where there were 120.
            assertEquals((0..55 step 5).map { it * 60_000L }, server.fetches)
            loop.cancel()
        }
    }

    @Test fun offlineItTriesLessAndLessOftenThenSendsTheWaitingEditWhenBackOnline() = runTest {
        val server = Server()
        deviceOnTestClock(server).use { device ->
            server.online = false
            device.sync.add(book)
            val loop = backgroundScope.launch { device.sync.keepInStep() }
            advanceTimeBy(15 * 60_000L)
            // Waits of 30 s, then 1, 2 and 4 minutes, then 5 from there on: 6 tries, not 30.
            assertEquals(minutes(0.0, 0.5, 1.5, 3.5, 7.5, 12.5), server.fetches)

            server.online = true
            advanceTimeBy(minutes(17.5).single() - currentTime)
            assertNull(server.books["alice"]?.get(book.id))
            runCurrent()
            assertEquals(book.id, server.books.getValue("alice").values.single().book.id)

            // Caught up, it is back to every five minutes.
            advanceTimeBy(minutes(5.0).single())
            runCurrent()
            assertEquals(minutes(17.5, 22.5), server.fetches.takeLast(2))
            loop.cancel()
        }
    }

    @Test fun anEditWhoseOwnUploadNeverRanGoesUpAtTheNextCheck() = runTest {
        val server = Server()
        deviceOnTestClock(server).use { device ->
            val loop = backgroundScope.launch { device.sync.keepInStep() }
            advanceTimeBy(45_000)
            device.sync.add(book)
            assertNull(server.books["alice"]?.get(book.id))
            advanceTimeBy(15_000)
            runCurrent()
            assertEquals(book.id, server.books.getValue("alice").values.single().book.id)
            assertEquals(minutes(0.0, 1.0), server.fetches)
            loop.cancel()
        }
    }

    @Test fun signedOutItAsksTheServerNothing() = runTest {
        val server = Server()
        deviceOnTestClock(server).use { device ->
            device.local.clearSession()
            val loop = backgroundScope.launch { device.sync.keepInStep() }
            advanceTimeBy(60 * 60_000L)
            assertEquals(emptyList(), server.fetches)
            loop.cancel()
        }
    }
}
