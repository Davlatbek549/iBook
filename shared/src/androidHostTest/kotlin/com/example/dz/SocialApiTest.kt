package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.ApiConfig
import com.example.dz.data.remote.api.KtorSocialApi
import com.example.dz.data.remote.api.createAuthHttpClient
import com.example.dz.data.repository.RemoteSocialRepository
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser
import io.ktor.http.content.TextContent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

/** The app's side of dz-server's `/friends`, against a stand-in server answering in its shapes. */
class SocialApiTest {

    private val baseUrl = "https://example.com/api/v1"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun session(token: String = "access") = FakeLocalDataSource().apply {
        saveUserSession("me", "Amelia", "amelia@hart.co", token, "refresh", true)
    }

    private fun repository(
        local: FakeLocalDataSource = session(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData,
    ): Pair<RemoteSocialRepository, () -> Unit> {
        val client = createAuthHttpClient(local, ApiConfig(baseUrl), MockEngine(handler))
        return RemoteSocialRepository(KtorSocialApi(client, baseUrl)) to { client.close() }
    }

    @Test
    fun `friends are read from the server's shape, with progress and the last-read instant`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val (repo, close) = repository { request ->
            seen += request
            respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json)
        }
        val friends = assertIs<AppResult.Success<List<Friend>>>(repo.getFriends()).data
        close()

        assertEquals(HttpMethod.Get, seen.single().method)
        assertEquals("/api/v1/friends", seen.single().url.encodedPath)
        assertEquals("Bearer access", seen.single().headers[HttpHeaders.Authorization])

        val maya = friends[0]
        assertEquals("Maya Okonjo", maya.name)
        assertEquals("https://cdn.example.com/u/maya.jpg", maya.avatarUrl)
        assertEquals("Snow Country", maya.currentBook?.title)
        assertEquals("Yasunari Kawabata", maya.currentBook?.authors?.single()?.name)
        assertEquals(55, maya.currentBookProgressPercent)
        // Jackson's microseconds survive the decode, so the instant is exactly the server's.
        assertEquals(Instant.parse("2026-12-01T09:15:30.482913Z"), maya.lastReadAt)

        val sena = friends[1]
        assertNull(sena.currentBook)
        assertNull(sena.currentBookProgressPercent)
        assertNull(sena.lastReadAt)
    }

    @Test
    fun `one friend is asked for by id, and a book never read has no last-read time`() = runBlocking {
        var path: String? = null
        val (repo, close) = repository { request ->
            path = request.url.encodedPath
            respond(SocialServerShapes.MAYA, HttpStatusCode.OK, json)
        }
        val maya = assertIs<AppResult.Success<Friend>>(repo.getFriendDetails(SocialServerShapes.MAYA_ID)).data
        close()

        assertEquals("/api/v1/friends/${SocialServerShapes.MAYA_ID}", path)
        assertEquals(12, maya.currentBookProgressPercent)
        assertNull(maya.lastReadAt)
        assertEquals(emptyList(), maya.currentBook?.authors)
    }

    @Test
    fun `someone who is not a friend comes back as not found`() = runBlocking {
        val (repo, close) = repository { respond(SocialServerShapes.FRIEND_NOT_FOUND, HttpStatusCode.NotFound, json) }
        val result = repo.getFriendDetails("stranger")
        close()
        assertEquals(AppResult.Error(AppError.NotFound), result)
    }

    @Test
    fun `an expired token is refreshed by the shared client, not by social`() = runBlocking {
        val local = session(token = "expired")
        var friendCalls = 0
        val (repo, close) = repository(local) { request ->
            when {
                request.url.encodedPath.endsWith("/auth/refresh") -> respond(
                    """{"token":"fresh","refreshToken":"refresh-2","expiresIn":900,
                       "user":{"id":"me","name":"Amelia","email":"amelia@hart.co","avatarUrl":null}}""",
                    HttpStatusCode.OK, json,
                )
                request.headers[HttpHeaders.Authorization] == "Bearer expired" ->
                    respond("""{"code":"Unauthorized","message":"token expired"}""", HttpStatusCode.Unauthorized, json)
                else -> {
                    friendCalls++
                    respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json)
                }
            }
        }
        val result = repo.getFriends()
        close()

        assertEquals(2, assertIs<AppResult.Success<List<Friend>>>(result).data.size)
        assertEquals(1, friendCalls)
        assertEquals("fresh", local.getToken())
    }

    @Test
    fun `nothing from one account is answered to the next`() = runBlocking {
        // Same repository, same client, the session swapped underneath them — as it is when
        // someone signs out and another account signs in without the app restarting.
        val local = session(token = "first-account")
        val (repo, close) = repository(local) { request ->
            when (request.headers[HttpHeaders.Authorization]) {
                "Bearer first-account" -> respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json)
                else -> respond("""{"friends":[]}""", HttpStatusCode.OK, json)
            }
        }
        assertEquals(2, assertIs<AppResult.Success<List<Friend>>>(repo.getFriends()).data.size)

        local.clearSession()
        local.saveUserSession("other", "Ben", "ben@example.com", "second-account", "refresh-b", true)
        val second = repo.getFriends()
        close()

        assertEquals(emptyList(), assertIs<AppResult.Success<List<Friend>>>(second).data)
    }

    @Test
    fun `pending requests are read with who sent them and when`() = runBlocking {
        var path: String? = null
        val (repo, close) = repository { request ->
            path = request.url.encodedPath
            respond(SocialServerShapes.FRIEND_REQUESTS, HttpStatusCode.OK, json)
        }
        val request = assertIs<AppResult.Success<List<FriendRequest>>>(repo.getFriendRequests()).data.single()
        close()

        assertEquals("/api/v1/friends/requests", path)
        assertEquals(SocialServerShapes.REQUEST_ID, request.id)
        assertEquals(SocialServerShapes.ROSA_ID, request.from.id)
        assertEquals("Rosa Iqbal", request.from.name)
        assertNull(request.from.avatarUrl)
        assertEquals(Instant.parse("2026-12-01T08:02:11.500194Z"), request.sentAt)
    }

    @Test
    fun `accepting posts to the request and answers with the new friend`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val (repo, close) = repository { request ->
            seen += request
            respond(SocialServerShapes.ROSA, HttpStatusCode.OK, json)
        }
        val friend = assertIs<AppResult.Success<Friend>>(repo.acceptFriendRequest(SocialServerShapes.REQUEST_ID)).data
        close()

        assertEquals(HttpMethod.Post, seen.single().method)
        assertEquals("/api/v1/friends/requests/${SocialServerShapes.REQUEST_ID}/accept", seen.single().url.encodedPath)
        assertEquals("Rosa Iqbal", friend.name)
        assertNull(friend.currentBook)
    }

    @Test
    fun `declining posts to the request and takes the empty 204 as done`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val (repo, close) = repository { request ->
            seen += request
            respond("", HttpStatusCode.NoContent)
        }
        val result = repo.declineFriendRequest(SocialServerShapes.REQUEST_ID)
        close()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(HttpMethod.Post, seen.single().method)
        assertEquals("/api/v1/friends/requests/${SocialServerShapes.REQUEST_ID}/decline", seen.single().url.encodedPath)
    }

    @Test
    fun `answering a request that is no longer pending comes back as not found`() = runBlocking {
        val (repo, close) = repository { respond(SocialServerShapes.REQUEST_NOT_FOUND, HttpStatusCode.NotFound, json) }
        val accepted = repo.acceptFriendRequest("gone")
        val declined = repo.declineFriendRequest("gone")
        close()
        assertEquals(AppResult.Error(AppError.NotFound), accepted)
        assertEquals(AppResult.Error(AppError.NotFound), declined)
    }

    @Test
    fun `suggested readers are read from the server's users list`() = runBlocking {
        var path: String? = null
        val (repo, close) = repository { request ->
            path = request.url.encodedPath
            respond(SocialServerShapes.SUGGESTED, HttpStatusCode.OK, json)
        }
        val users = assertIs<AppResult.Success<List<SocialUser>>>(repo.getSuggestedReaders()).data
        close()

        assertEquals("/api/v1/friends/suggested", path)
        assertEquals(listOf("Rosa Iqbal", "Tomas Élan"), users.map { it.name })
        assertEquals("https://cdn.example.com/u/tomas.jpg", users[1].avatarUrl)
    }

    @Test
    fun `adding someone posts their id as targetUserId and takes the 201 as sent`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val (repo, close) = repository { request ->
            seen += request
            respond(SocialServerShapes.REQUEST_SENT, HttpStatusCode.Created, json)
        }
        val result = repo.sendFriendRequest(SocialServerShapes.ROSA_ID)
        close()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(HttpMethod.Post, seen.single().method)
        assertEquals("/api/v1/friends/requests", seen.single().url.encodedPath)
        val body = Json.parseToJsonElement((seen.single().body as TextContent).text).jsonObject
        assertEquals(setOf("targetUserId"), body.keys)
        assertEquals(SocialServerShapes.ROSA_ID, body.getValue("targetUserId").jsonPrimitive.content)
    }

    @Test
    fun `a refused request says why, by the server's own code`() = runBlocking {
        val answers = ArrayDeque(
            listOf(
                HttpStatusCode.Conflict to SocialServerShapes.ALREADY_PENDING,
                HttpStatusCode.Conflict to SocialServerShapes.ALREADY_FRIENDS,
                HttpStatusCode.BadRequest to SocialServerShapes.SELF_REQUEST,
                HttpStatusCode.NotFound to SocialServerShapes.USER_NOT_FOUND,
            )
        )
        val (repo, close) = repository {
            val (status, body) = answers.removeFirst()
            respond(body, status, json)
        }
        val results = List(4) { repo.sendFriendRequest("someone") }
        close()

        assertEquals(
            listOf<AppResult<Unit>>(
                AppResult.Error(AppError.FriendRequest(AppError.FriendRequestReason.AlreadyPending)),
                AppResult.Error(AppError.FriendRequest(AppError.FriendRequestReason.AlreadyFriends)),
                AppResult.Error(AppError.FriendRequest(AppError.FriendRequestReason.SelfRequest)),
                // Not one of the friend codes: mapped by status, as every other call is.
                AppResult.Error(AppError.NotFound),
            ),
            results,
        )
    }

    @Test
    fun `a list from before mute and archive existed reads as neither`() = runBlocking {
        val (repo, close) = repository { respond(SocialServerShapes.FRIENDS, HttpStatusCode.OK, json) }
        val friends = assertIs<AppResult.Success<List<Friend>>>(repo.getFriends()).data
        close()
        assertEquals(listOf(false), friends.map { it.muted }.distinct())
        assertEquals(listOf(false), friends.map { it.archived }.distinct())
    }

    @Test
    fun `muting patches the friend with muted alone, and reads the flags back`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val (repo, close) = repository { request ->
            seen += request
            respond(SocialServerShapes.MAYA_MUTED, HttpStatusCode.OK, json)
        }
        val friend = assertIs<AppResult.Success<Friend>>(repo.setFriendPreferences(SocialServerShapes.MAYA_ID, muted = true)).data
        close()

        assertEquals(HttpMethod.Patch, seen.single().method)
        assertEquals("/api/v1/friends/${SocialServerShapes.MAYA_ID}", seen.single().url.encodedPath)
        val body = Json.parseToJsonElement((seen.single().body as TextContent).text).jsonObject
        assertEquals(setOf("muted"), body.keys, "the flag not being changed is left out, so the server keeps it")
        assertEquals("true", body.getValue("muted").jsonPrimitive.content)
        assertEquals(true, friend.muted)
        assertEquals(false, friend.archived)
    }

    @Test
    fun `deleting a friend sends DELETE and takes the empty 204 as done`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val (repo, close) = repository { request ->
            seen += request
            respond("", HttpStatusCode.NoContent)
        }
        val result = repo.removeFriend(SocialServerShapes.MAYA_ID)
        close()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(HttpMethod.Delete, seen.single().method)
        assertEquals("/api/v1/friends/${SocialServerShapes.MAYA_ID}", seen.single().url.encodedPath)
    }

    @Test
    fun `muting or deleting someone who is no longer a friend comes back as not found`() = runBlocking {
        val (repo, close) = repository { respond(SocialServerShapes.FRIEND_NOT_FOUND, HttpStatusCode.NotFound, json) }
        val muted = repo.setFriendPreferences("gone", muted = true)
        val removed = repo.removeFriend("gone")
        close()
        assertEquals(AppResult.Error(AppError.NotFound), muted)
        assertEquals(AppResult.Error(AppError.NotFound), removed)
    }
}
