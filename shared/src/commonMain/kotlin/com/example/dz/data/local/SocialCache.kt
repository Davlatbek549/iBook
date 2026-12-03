package com.example.dz.data.local

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * The last friends, requests, chats, threads and notifications dz-server sent, kept so a screen
 * can open on them while it asks again. dz-server sleeps when idle and can take a minute to
 * answer the first request, and without this every one of those screens opened empty and spun.
 *
 * Kept per account, the way `ReadingDataSync` keeps its snapshots: each key carries the account's
 * id, so signing in as someone else never shows the last person's friends, and signing back in
 * finds your own again. Erasing an account takes its keys with it (see `LocalDataSourceImpl`).
 *
 * What is stored is the server's own JSON shapes, so a cached answer is mapped exactly as a fresh
 * one is. Anything that no longer parses — an older shape after an update — reads as nothing.
 */
class SocialCache(
    private val local: LocalDataSource,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val writes = Mutex()

    /**
     * Who a request is being made for. Taken before the request and handed to [write] after it,
     * so an answer that arrives once the reader has switched accounts is filed under the account
     * that asked, not the one signed in now.
     */
    fun account(): String? = local.getUserId()

    /** The signed-in account's copy of [name], or null when there is none. */
    suspend fun <T> read(name: String, serializer: KSerializer<T>): T? = withContext(io) {
        val account = local.getUserId() ?: return@withContext null
        val stored = local.getSetting(key(account, name))
        if (stored.isEmpty()) null else runCatching { json.decodeFromString(serializer, stored) }.getOrNull()
    }

    suspend fun <T> write(account: String?, name: String, serializer: KSerializer<T>, value: T) {
        if (account == null) return
        withContext(io) {
            writes.withLock { local.saveSetting(key(account, name), json.encodeToString(serializer, value)) }
        }
    }

    /** Changes the signed-in account's copy of [name] in place; nothing happens if there is none. */
    suspend fun <T> update(name: String, serializer: KSerializer<T>, change: (T) -> T) {
        withContext(io) {
            writes.withLock {
                val account = local.getUserId() ?: return@withLock
                val stored = local.getSetting(key(account, name)).ifEmpty { return@withLock }
                val current = runCatching { json.decodeFromString(serializer, stored) }.getOrNull() ?: return@withLock
                local.saveSetting(key(account, name), json.encodeToString(serializer, change(current)))
            }
        }
    }

    private fun key(account: String, name: String) = "$PREFIX${account}_$name"

    companion object {
        const val PREFIX = "social_cache_account_"

        const val FRIENDS = "friends"
        const val FRIEND_REQUESTS = "friend_requests"
        const val CHATS = "chats"
        const val NOTIFICATIONS = "notifications"
        fun thread(friendId: String) = "thread_$friendId"

        /**
         * The newest messages of a thread that are kept. Enough to fill the screen on opening, and
         * all of it is replaced by the server's whole thread a moment later.
         */
        const val THREAD_MESSAGES = 100
    }
}
