package com.example.dz

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.LocalDataSourceImpl
import com.example.dz.data.local.SocialCache
import com.example.dz.data.remote.api.ApiConfig
import com.example.dz.data.remote.api.KtorChatApi
import com.example.dz.data.remote.api.KtorNotificationApi
import com.example.dz.data.remote.api.KtorSocialApi
import com.example.dz.data.remote.api.createAuthHttpClient
import com.example.dz.data.repository.RemoteChatRepository
import com.example.dz.data.repository.RemoteNotificationRepository
import com.example.dz.data.repository.RemoteSocialRepository
import com.russhwolf.settings.MapSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The last friends, requests, chats, threads and notifications, kept per account so those screens
 * open on something while a sleeping server wakes. Real settings underneath, so the keys and the
 * erasing are the ones the app uses.
 */
class SocialCacheTest {

    private val baseUrl = "https://example.com/api/v1"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val names = ListSerializer(String.serializer())

    private fun device() = LocalDataSourceImpl(MapSettings())

    private fun LocalDataSourceImpl.signIn(userId: String) =
        saveUserSession(userId, "Reader $userId", "$userId@example.com", "access-$userId", "refresh-$userId", true)

    // ── The cache ─────────────────────────────────────────────────────────────────────────────

    @Test
    fun `each account sees only its own copy, and finds it again on signing back in`() = runBlocking {
        val local = device()
        val cache = SocialCache(local, Dispatchers.Unconfined)
        local.signIn("alice")
        cache.write(cache.account(), SocialCache.FRIENDS, names, listOf("maya"))

        local.clearSession()
        local.signIn("bob")
        assertNull(cache.read(SocialCache.FRIENDS, names), "Bob is not shown Alice's friends")

        local.clearSession()
        local.signIn("alice")
        assertEquals(listOf("maya"), cache.read(SocialCache.FRIENDS, names))
    }

    @Test
    fun `signed out, nothing is read and nothing is kept`() = runBlocking {
        val local = device()
        val cache = SocialCache(local, Dispatchers.Unconfined)
        cache.write(cache.account(), SocialCache.FRIENDS, names, listOf("maya"))
        assertNull(cache.read(SocialCache.FRIENDS, names))
        assertTrue(local.getSetting("${SocialCache.PREFIX}null_${SocialCache.FRIENDS}").isEmpty())
    }

    @Test
    fun `a kept copy that no longer parses reads as nothing rather than failing the screen`() = runBlocking {
        val local = device().apply { signIn("alice") }
        local.saveSetting("${SocialCache.PREFIX}alice_${SocialCache.FRIENDS}", """{"an older shape":true}""")
        assertNull(SocialCache(local, Dispatchers.Unconfined).read(SocialCache.FRIENDS, names))
    }

    @Test
    fun `reading and writing happen off the caller's thread`() = runBlocking {
        val io = CountingDispatcher()
        val local = device().apply { signIn("alice") }
        val cache = SocialCache(local, io)

        cache.write(cache.account(), SocialCache.FRIENDS, names, listOf("maya"))
        cache.read(SocialCache.FRIENDS, names)
        cache.update(SocialCache.FRIENDS, names) { it + "sena" }

        assertEquals(3, io.dispatches)
    }

    @Test
    fun `erasing an account takes what was kept for it, and leaves another account's`() = runBlocking {
        val local = device()
        val cache = SocialCache(local, Dispatchers.Unconfined)
        local.signIn("bob")
        cache.write("bob", SocialCache.FRIENDS, names, listOf("rosa"))
        local.clearSession()
        local.signIn("alice")
        for (name in listOf(SocialCache.FRIENDS, SocialCache.FRIEND_REQUESTS, SocialCache.CHATS, SocialCache.NOTIFICATIONS, SocialCache.thread("maya"))) {
            cache.write("alice", name, names, listOf("x"))
        }

        local.clearUserData()

        assertTrue(local.getSetting("${SocialCache.PREFIX}alice_${SocialCache.FRIENDS}").isEmpty())
        assertTrue(local.getSetting("${SocialCache.PREFIX}alice_${SocialCache.thread("maya")}").isEmpty())
        assertTrue(local.getSetting("${SocialCache.PREFIX}alice_${SocialCache.NOTIFICATIONS}").isEmpty())
        local.signIn("bob")
        assertEquals(listOf("rosa"), cache.read(SocialCache.FRIENDS, names), "Bob's copy is not Alice's to erase")
    }

    // ── What the repositories keep ────────────────────────────────────────────────────────────

    @Test
    fun `friends, requests, chats and notifications are kept when the server answers`() = runBlocking {
        val local = device().apply { signIn(SocialServerShapes.ME_ID) }
        val cache = SocialCache(local, Dispatchers.Unconfined)
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/friends" -> respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json)
                "/api/v1/friends/requests" -> respond(SocialServerShapes.FRIEND_REQUESTS, HttpStatusCode.OK, json)
                "/api/v1/chats" -> respond(SocialServerShapes.CHATS, HttpStatusCode.OK, json)
                else -> respond(SocialServerShapes.NOTIFICATIONS, HttpStatusCode.OK, json)
            }
        }).use { client ->
            val social = RemoteSocialRepository(KtorSocialApi(client, baseUrl), cache)
            val chats = RemoteChatRepository(KtorChatApi(client, baseUrl), local, cache)
            val notifications = RemoteNotificationRepository(KtorNotificationApi(client, baseUrl), cache)
            assertNull(social.getCachedFriends(), "nothing kept before the first answer")

            social.getFriends(); social.getFriendRequests(); chats.getChats(); notifications.getNotifications()

            assertEquals((social.getFriends() as AppResult.Success).data, social.getCachedFriends())
            assertEquals((social.getFriendRequests() as AppResult.Success).data, social.getCachedFriendRequests())
            assertEquals((chats.getChats() as AppResult.Success).data, chats.getCachedChats())
            assertEquals((notifications.getNotifications() as AppResult.Success).data, notifications.getCachedNotifications())
        }
    }

    @Test
    fun `a failed answer leaves what was kept as it was`() = runBlocking {
        val local = device().apply { signIn(SocialServerShapes.ME_ID) }
        val cache = SocialCache(local, Dispatchers.Unconfined)
        var up = true
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine {
            if (up) respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json)
            else respond("", HttpStatusCode.ServiceUnavailable)
        }).use { client ->
            val social = RemoteSocialRepository(KtorSocialApi(client, baseUrl), cache)
            social.getFriends()
            up = false
            assertTrue(social.getFriends() is AppResult.Error)
            assertEquals(listOf(SocialServerShapes.MAYA_ID, SocialServerShapes.SENA_ID), social.getCachedFriends()?.map { it.id })
        }
    }

    @Test
    fun `an answer that arrives after switching accounts is kept for the account that asked`() = runBlocking {
        val local = device().apply { signIn("alice") }
        val cache = SocialCache(local, Dispatchers.Unconfined)
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine {
            // The server was asleep; by the time Alice's friends come back, Bob has signed in.
            local.clearSession()
            local.signIn("bob")
            respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json)
        }).use { client ->
            val social = RemoteSocialRepository(KtorSocialApi(client, baseUrl), cache)
            social.getFriends()

            assertNull(social.getCachedFriends(), "Alice's friends are not Bob's")
            local.clearSession()
            local.signIn("alice")
            assertEquals(2, social.getCachedFriends()?.size)
        }
    }

    @Test
    fun `a thread keeps only its newest hundred messages, oldest first`() = runBlocking {
        val local = device().apply { signIn(SocialServerShapes.ME_ID) }
        val cache = SocialCache(local, Dispatchers.Unconfined)
        val thread = (1..150).joinToString(",", """{"messages":[""", "]}") { n ->
            """{"id":"m-$n","senderId":"${SocialServerShapes.MAYA_ID}","recipientId":"${SocialServerShapes.ME_ID}",""" +
                """"text":"$n","createdAt":"2026-12-01T09:${(n / 60).toString().padStart(2, '0')}:${(n % 60).toString().padStart(2, '0')}Z","readAt":null}"""
        }
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine { respond(thread, HttpStatusCode.OK, json) }).use { client ->
            val chats = RemoteChatRepository(KtorChatApi(client, baseUrl), local, cache)
            assertEquals(150, (chats.getMessages(SocialServerShapes.MAYA_ID) as AppResult.Success).data.size)

            val kept = chats.getCachedMessages(SocialServerShapes.MAYA_ID)!!
            assertEquals(SocialCache.THREAD_MESSAGES, kept.size)
            assertEquals("m-51", kept.first().id)
            assertEquals("m-150", kept.last().id)
            assertNull(chats.getCachedMessages(SocialServerShapes.SENA_ID), "each thread is kept on its own")
        }
    }

    @Test
    fun `marking a notification read marks the kept copy too`() = runBlocking {
        val local = device().apply { signIn(SocialServerShapes.ME_ID) }
        val cache = SocialCache(local, Dispatchers.Unconfined)
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine { request: HttpRequestData ->
            if (request.method == HttpMethod.Get) respond(SocialServerShapes.NOTIFICATIONS, HttpStatusCode.OK, json)
            else respond(SocialServerShapes.NOTIFICATION_READ, HttpStatusCode.OK, json)
        }).use { client ->
            val notifications = RemoteNotificationRepository(KtorNotificationApi(client, baseUrl), cache)
            notifications.getNotifications()
            assertEquals(false, notifications.getCachedNotifications()!!.first { it.id == "n-3" }.isRead)

            notifications.markAsRead("n-3")

            val kept = notifications.getCachedNotifications()!!
            assertEquals(true, kept.first { it.id == "n-3" }.isRead)
            assertEquals(listOf("n-3", "n-2", "n-1"), kept.map { it.id }, "the rest are left as they were")
        }
    }

    /** Runs what it is handed straight away, counting how often it was asked to. */
    private class CountingDispatcher : CoroutineDispatcher() {
        var dispatches = 0
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatches++
            block.run()
        }
    }
}
