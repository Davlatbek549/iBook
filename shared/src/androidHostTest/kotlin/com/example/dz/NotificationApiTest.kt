package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.ApiConfig
import com.example.dz.data.remote.api.KtorNotificationApi
import com.example.dz.data.remote.api.createAuthHttpClient
import com.example.dz.data.repository.RemoteNotificationRepository
import com.example.dz.domain.model.AppNotification
import com.example.dz.domain.model.NotificationCategory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The app's side of dz-server's `/notifications`, against a stand-in server answering in its shapes. */
class NotificationApiTest {

    private val baseUrl = "https://example.com/api/v1"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun session(token: String = "access") = FakeLocalDataSource().apply {
        saveUserSession("me", "Amelia", "amelia@hart.co", token, "refresh", true)
    }

    @Test
    fun `the feed is read with each notification's category, read state and real time`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val local = session()
        val notifications = createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine { request ->
            seen += request
            respond(SocialServerShapes.NOTIFICATIONS, HttpStatusCode.OK, json)
        }).use { client ->
            assertIs<AppResult.Success<List<AppNotification>>>(
                RemoteNotificationRepository(KtorNotificationApi(client, baseUrl)).getNotifications()
            ).data
        }

        assertEquals(HttpMethod.Get, seen.single().method)
        assertEquals("/api/v1/notifications", seen.single().url.encodedPath)
        assertEquals(listOf("n-3", "n-2", "n-1"), notifications.map { it.id })

        val chat = notifications[0]
        assertEquals(NotificationCategory.Chat, chat.category)
        assertEquals("Maya Okonjo", chat.title)
        assertFalse(chat.isRead)
        assertEquals(Instant.parse("2026-12-01T09:21:10.010422Z"), chat.createdAt)

        assertEquals(NotificationCategory.Friends, notifications[1].category)
        assertTrue(notifications[1].isRead)
        // A category added on the server after this build still lists, rather than failing the feed.
        assertEquals(NotificationCategory.Other, notifications[2].category)
    }

    @Test
    fun `marking one read patches it and answers with it read`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val read = createAuthHttpClient(session(), ApiConfig(baseUrl), MockEngine { request ->
            seen += request
            respond(SocialServerShapes.NOTIFICATION_READ, HttpStatusCode.OK, json)
        }).use { client ->
            assertIs<AppResult.Success<AppNotification>>(
                RemoteNotificationRepository(KtorNotificationApi(client, baseUrl)).markAsRead("n-3")
            ).data
        }

        assertEquals(HttpMethod.Patch, seen.single().method)
        assertEquals("/api/v1/notifications/n-3/read", seen.single().url.encodedPath)
        assertTrue(read.isRead)
    }

    @Test
    fun `someone else's notification is not found`() = runBlocking {
        val result = createAuthHttpClient(session(), ApiConfig(baseUrl), MockEngine {
            respond(SocialServerShapes.NOTIFICATION_NOT_FOUND, HttpStatusCode.NotFound, json)
        }).use { client -> RemoteNotificationRepository(KtorNotificationApi(client, baseUrl)).markAsRead("theirs") }

        assertEquals(AppResult.Error(AppError.NotFound), result)
    }

    @Test
    fun `the next account to sign in gets its own feed, not the last one's`() = runBlocking {
        val local = session(token = "first-account")
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine { request ->
            when (request.headers[HttpHeaders.Authorization]) {
                "Bearer first-account" -> respond(SocialServerShapes.NOTIFICATIONS, HttpStatusCode.OK, json)
                else -> respond("""{"notifications":[]}""", HttpStatusCode.OK, json)
            }
        }).use { client ->
            val repo = RemoteNotificationRepository(KtorNotificationApi(client, baseUrl))
            assertEquals(3, assertIs<AppResult.Success<List<AppNotification>>>(repo.getNotifications()).data.size)

            local.clearSession()
            local.saveUserSession("other", "Ben", "ben@example.com", "second-account", "refresh-b", true)

            assertEquals(emptyList(), assertIs<AppResult.Success<List<AppNotification>>>(repo.getNotifications()).data)
        }
    }
}
