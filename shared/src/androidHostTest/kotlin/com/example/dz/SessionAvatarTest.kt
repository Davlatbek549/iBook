package com.example.dz

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.LocalDataSourceImpl
import com.example.dz.data.remote.api.ApiConfig
import com.example.dz.data.remote.api.KtorAuthApi
import com.example.dz.data.remote.api.KtorProfileApi
import com.example.dz.data.remote.api.createAuthHttpClient
import com.example.dz.data.repository.RemoteAuthRepository
import com.example.dz.data.repository.RemoteProfileRepository
import com.example.dz.data.repository.UserRepositoryImpl
import com.example.dz.domain.model.ProfileImage
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Home, Profile and Settings show the reader's photo from the session on this device, so every
 * answer from the server that carries it has to land there: signing in, opening or saving Edit
 * Profile, uploading or removing a photo. Token refresh is covered in [SessionRefreshTest].
 */
class SessionAvatarTest {

    private val baseUrl = "https://example.com/api/v1"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val photo = "https://example.com/files/avatars/a1.jpg"

    private fun profileJson(avatarUrl: String?) = """
        {"user":{"id":"u1","name":"Amelia Hart","email":"amelia@hart.co","emailVerified":true,
                 "username":"amelia.reads","avatarUrl":${avatarUrl?.let { "\"$it\"" } ?: "null"},"bannerUrl":null},
         "profileVisibility":"OPEN"}
    """.trimIndent()

    private fun signedIn() = FakeLocalDataSource().apply {
        saveUserSession("u1", "Amelia", "amelia@hart.co", "access", "refresh", true)
    }

    @Test
    fun `signing in keeps the photo the server sends with the user`() = runBlocking {
        val engine = MockEngine {
            respond(
                """{"token":"t","refreshToken":"r","expiresIn":900,
                    "user":{"id":"u1","name":"Amelia Hart","email":"amelia@hart.co","avatarUrl":"$photo","emailVerified":true}}""",
                HttpStatusCode.OK,
                json,
            )
        }
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val local = FakeLocalDataSource()

        RemoteAuthRepository(KtorAuthApi(client, baseUrl), local).login("amelia@hart.co", "pw")

        assertEquals(photo, local.getUserAvatarUrl())
    }

    @Test
    fun `a new photo, and then removing it, update the session`() = runBlocking {
        var answer = profileJson(photo)
        val engine = MockEngine { respond(answer, HttpStatusCode.OK, json) }
        val local = signedIn()
        createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            val repository = RemoteProfileRepository(KtorProfileApi(client, baseUrl), local)

            repository.uploadImage(ProfileImage.Photo, byteArrayOf(1))
            assertEquals(photo, local.getUserAvatarUrl())

            answer = profileJson(null)
            repository.removeImage(ProfileImage.Photo)
            assertNull(local.getUserAvatarUrl())
        }
    }

    @Test
    fun `opening Edit Profile refreshes a session that has no photo yet`() = runBlocking {
        val engine = MockEngine { respond(profileJson(photo), HttpStatusCode.OK, json) }
        val local = signedIn()
        createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            RemoteProfileRepository(KtorProfileApi(client, baseUrl), local).getEditableProfile()
        }
        assertEquals(photo, local.getUserAvatarUrl())
        // The tokens are untouched by it.
        assertEquals("access", local.getToken())
    }

    @Test
    fun `the user the screens read carries the photo`() = runBlocking {
        val local = signedIn().apply { setUserAvatarUrl(photo) }

        val profile = assertIs<AppResult.Success<com.example.dz.domain.model.UserProfile>>(UserRepositoryImpl(local).getProfile())

        assertEquals(photo, profile.data.user.avatarUrl)
    }

    @Test
    fun `signing out forgets the photo`() {
        val local = LocalDataSourceImpl(MapSettings())
        local.saveUserSession("u1", "Amelia", "amelia@hart.co", "access", "refresh", true)
        local.setUserAvatarUrl(photo)

        local.clearSession()

        assertNull(local.getUserAvatarUrl())
    }

    @Test
    fun `a blank photo is stored as no photo`() {
        val local = LocalDataSourceImpl(MapSettings())
        local.setUserAvatarUrl("  ")
        assertNull(local.getUserAvatarUrl())
    }
}
