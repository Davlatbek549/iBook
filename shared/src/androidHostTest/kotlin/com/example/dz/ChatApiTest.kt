package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.ApiConfig
import com.example.dz.data.remote.api.KtorChatApi
import com.example.dz.data.remote.api.createAuthHttpClient
import com.example.dz.data.repository.RemoteChatRepository
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.model.Message
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The app's side of dz-server's `/messages/{friendId}` and `/chats`, against a stand-in server answering in its shapes. */
class ChatApiTest {

    private val baseUrl = "https://example.com/api/v1"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun session(userId: String = SocialServerShapes.ME_ID) = FakeLocalDataSource().apply {
        saveUserSession(userId, "Amelia", "amelia@hart.co", "access", "refresh", true)
    }

    private fun <T> withRepository(
        local: FakeLocalDataSource = session(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: suspend (RemoteChatRepository) -> T,
    ): T = runBlocking {
        createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine(handler)).use { client ->
            block(RemoteChatRepository(KtorChatApi(client, baseUrl), local))
        }
    }

    @Test
    fun `a thread is read oldest first, with real instants and whose message is whose`() {
        var seen: HttpRequestData? = null
        val messages = withRepository(handler = { request ->
            seen = request
            respond(SocialServerShapes.MESSAGES, HttpStatusCode.OK, json)
        }) { repo -> assertIs<AppResult.Success<List<Message>>>(repo.getMessages(SocialServerShapes.MAYA_ID)).data }

        assertEquals(HttpMethod.Get, seen!!.method)
        assertEquals("/api/v1/messages/${SocialServerShapes.MAYA_ID}", seen!!.url.encodedPath)

        val (hers, mine) = messages
        assertFalse(hers.isMine)
        assertEquals(SocialServerShapes.MAYA_ID, hers.senderId)
        assertEquals(SocialServerShapes.ME_ID, hers.recipientId)
        assertEquals(Instant.parse("2026-11-30T21:04:52.118406Z"), hers.sentAt)
        assertEquals(Instant.parse("2026-12-01T09:20:03.700012Z"), hers.readAt)

        assertTrue(mine.isMine)
        assertEquals("Take the minute.", mine.text)
        assertNull(mine.readAt)
    }

    @Test
    fun `sending posts the text as JSON and answers with the stored message`() {
        var seen: HttpRequestData? = null
        val sent = withRepository(handler = { request ->
            seen = request
            respond(SocialServerShapes.SENT, HttpStatusCode.Created, json)
        }) { repo ->
            assertIs<AppResult.Success<Message>>(repo.sendMessage(SocialServerShapes.MAYA_ID, "Reading it after this one.")).data
        }

        assertEquals(HttpMethod.Post, seen!!.method)
        assertEquals("/api/v1/messages/${SocialServerShapes.MAYA_ID}", seen!!.url.encodedPath)
        val body = Json.parseToJsonElement((seen!!.body as TextContent).text).jsonObject
        assertEquals(setOf("text"), body.keys)
        assertEquals("Reading it after this one.", body.getValue("text").jsonPrimitive.content)

        assertEquals("m-3", sent.id)
        assertTrue(sent.isMine)
        assertEquals(Instant.parse("2026-12-01T09:30:00.25Z"), sent.sentAt)
    }

    @Test
    fun `a thread with someone who is not a friend is not found, and a refused send is an error`() {
        val (thread, send) = withRepository(handler = { request ->
            if (request.method == HttpMethod.Get) {
                respond(SocialServerShapes.FRIEND_NOT_FOUND, HttpStatusCode.NotFound, json)
            } else {
                respond(SocialServerShapes.MESSAGE_INVALID, HttpStatusCode.BadRequest, json)
            }
        }) { repo -> repo.getMessages("stranger") to repo.sendMessage(SocialServerShapes.MAYA_ID, " ") }

        assertEquals(AppResult.Error(AppError.NotFound), thread)
        assertIs<AppResult.Error>(send)
    }

    @Test
    fun `the chats overview gives each friend's unread count, and a friend never written to has none`() {
        var seen: HttpRequestData? = null
        val chats = withRepository(handler = { request ->
            seen = request
            respond(SocialServerShapes.CHATS, HttpStatusCode.OK, json)
        }) { repo -> assertIs<AppResult.Success<List<ChatSummary>>>(repo.getChats()).data }

        assertEquals(HttpMethod.Get, seen!!.method)
        assertEquals("/api/v1/chats", seen!!.url.encodedPath)

        val (maya, sena) = chats
        assertEquals(SocialServerShapes.MAYA_ID, maya.friendId)
        assertEquals(2, maya.unreadCount)
        assertEquals("Which chapter?", maya.lastMessage?.text)
        assertFalse(maya.lastMessage!!.isMine)
        assertEquals(SocialServerShapes.SENA_ID, sena.friendId)
        assertEquals(0, sena.unreadCount)
        assertNull(sena.lastMessage)
    }

    @Test
    fun `whose message is whose follows whoever is signed in now`() {
        // The same thread, read by Maya: now hers is the one that is "mine".
        val messages = withRepository(
            local = session(userId = SocialServerShapes.MAYA_ID),
            handler = { respond(SocialServerShapes.MESSAGES, HttpStatusCode.OK, json) },
        ) { repo -> assertIs<AppResult.Success<List<Message>>>(repo.getMessages(SocialServerShapes.ME_ID)).data }

        assertEquals(listOf(true, false), messages.map { it.isMine })
    }
}
