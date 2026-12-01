package com.example.dz

import com.example.dz.core.error.AppError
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
 * Home, Profile and Settings show the reader's photo, banner, speciality and visibility from the session on
 * this device, so every answer from the server that carries them has to land there: signing in,
 * any read or save of the profile, uploading or removing a picture. Token refresh is covered in
 * [SessionRefreshTest].
 */
class SessionIdentityTest {

    private val baseUrl = "https://example.com/api/v1"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val photo = "https://example.com/files/avatars/a1.jpg"

    private fun quoted(value: String?) = value?.let { "\"$it\"" } ?: "null"

    private fun profileJson(
        avatarUrl: String?,
        bannerUrl: String? = null,
        speciality: String? = null,
        specialityKind: String? = null,
        visibility: String = "OPEN",
    ) = """
        {"user":{"id":"u1","name":"Amelia Hart","email":"amelia@hart.co","emailVerified":true,
                 "username":"amelia.reads","avatarUrl":${quoted(avatarUrl)},"bannerUrl":${quoted(bannerUrl)}},
         "speciality":${quoted(speciality)},"specialityKind":${quoted(specialityKind)},
         "profileVisibility":"$visibility"}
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

    @Test
    fun `reading the profile keeps the banner and speciality for Profile`() = runBlocking {
        val banner = "https://example.com/files/banners/b1.jpg"
        val engine = MockEngine {
            respond(profileJson(photo, banner, "Book editor at a small press", "WORK"), HttpStatusCode.OK, json)
        }
        val local = signedIn()
        createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            RemoteProfileRepository(KtorProfileApi(client, baseUrl), local).getEditableProfile()
        }

        assertEquals(banner, local.getUserBannerUrl())
        assertEquals("Book editor at a small press", local.getUserSpeciality())
        assertEquals("Work", local.getUserSpecialityKind())

        val profile = assertIs<AppResult.Success<com.example.dz.domain.model.UserProfile>>(UserRepositoryImpl(local).getProfile()).data
        assertEquals(banner, profile.bannerUrl)
        assertEquals("Book editor at a small press", profile.speciality)
        assertEquals(com.example.dz.domain.model.SpecialityKind.Work, profile.specialityKind)
    }

    @Test
    fun `a speciality cleared on the server is cleared here, kind and all`() = runBlocking {
        val engine = MockEngine { respond(profileJson(photo), HttpStatusCode.OK, json) }
        val local = signedIn().apply { setUserProfileExtras("https://cdn/b.jpg", "Student", "STUDY", "Private") }
        createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            RemoteProfileRepository(KtorProfileApi(client, baseUrl), local).getEditableProfile()
        }

        assertNull(local.getUserBannerUrl())
        assertNull(local.getUserSpeciality())
        assertNull(local.getUserSpecialityKind())
    }

    @Test
    fun `signing out forgets the banner, speciality and visibility`() {
        val local = LocalDataSourceImpl(MapSettings())
        local.saveUserSession("u1", "Amelia", "amelia@hart.co", "access", "refresh", true)
        local.setUserProfileExtras("https://cdn/b.jpg", "Student", "STUDY", "Private")

        local.clearSession()

        assertNull(local.getUserBannerUrl())
        assertNull(local.getUserSpeciality())
        assertNull(local.getUserSpecialityKind())
        assertNull(local.getUserProfileVisibility())
    }

    @Test
    fun `reading the profile keeps its visibility for Settings`() = runBlocking {
        val engine = MockEngine { respond(profileJson(photo, visibility = "PRIVATE"), HttpStatusCode.OK, json) }
        val local = signedIn()
        createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            RemoteProfileRepository(KtorProfileApi(client, baseUrl), local).getEditableProfile()
        }

        val profile = assertIs<AppResult.Success<com.example.dz.domain.model.UserProfile>>(UserRepositoryImpl(local).getProfile()).data
        assertEquals(com.example.dz.domain.model.ProfileVisibility.Private, profile.visibility)
    }

    @Test
    fun `visibility is unknown until the profile has been read`() = runBlocking {
        val profile = assertIs<AppResult.Success<com.example.dz.domain.model.UserProfile>>(UserRepositoryImpl(signedIn()).getProfile()).data
        assertNull(profile.visibility)
    }

    @Test
    fun `a kind without its text is not kept`() {
        val local = LocalDataSourceImpl(MapSettings())
        local.setUserProfileExtras(null, "  ", "STUDY", null)
        assertNull(local.getUserSpecialityKind())
    }

    @Test
    fun `changing the email puts the new address in the session`() = runBlocking {
        val moved = profileJson(photo).replace("\"email\":\"amelia@hart.co\"", "\"email\":\"amelia@new.co\"")
        val engine = MockEngine { request ->
            if (request.url.encodedPath.endsWith("/email/change")) {
                respond("", HttpStatusCode.NoContent)
            } else {
                respond(moved, HttpStatusCode.OK, json)
            }
        }
        val local = signedIn()
        createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            val repository = RemoteProfileRepository(KtorProfileApi(client, baseUrl), local)

            assertIs<AppResult.Success<Unit>>(repository.startEmailChange("amelia@new.co", "secret-pass"))
            assertEquals("amelia@hart.co", local.getUserEmail())

            repository.confirmEmailChange("123456")
        }
        assertEquals("amelia@new.co", local.getUserEmail())
        assertEquals("access", local.getToken())
    }

    @Test
    fun `an email change refused by the server comes back as its reason, not a lost session`() = runBlocking {
        val engine = MockEngine {
            respond("""{"code":"WrongCode","message":"That code is not right"}""", HttpStatusCode.BadRequest, json)
        }
        val local = signedIn()
        val result = createAuthHttpClient(local, ApiConfig(baseUrl), engine).use { client ->
            RemoteProfileRepository(KtorProfileApi(client, baseUrl), local).confirmEmailChange("000000")
        }
        assertEquals(AppResult.Error(AppError.Profile(AppError.ProfileReason.WrongCode)), result)
        assertEquals("access", local.getToken())
    }
}
