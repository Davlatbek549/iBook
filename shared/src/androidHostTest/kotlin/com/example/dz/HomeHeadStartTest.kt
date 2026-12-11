package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.KtorGutendexApi
import com.example.dz.data.remote.api.KtorOpenLibraryApi
import com.example.dz.data.repository.RemoteBookRepository
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category
import com.example.dz.domain.model.User
import com.example.dz.domain.repository.AuthRepository
import com.example.dz.domain.repository.BookRepository
import com.example.dz.domain.usecase.auth.GetCurrentUserUseCase
import com.example.dz.domain.usecase.book.WarmUpHomeCatalogueUseCase
import com.example.dz.presentation.splash.SplashEffect
import com.example.dz.presentation.splash.SplashViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The splash asks for Home's catalogue as the app opens and does not wait for it; Home's own asks
 * then join those requests, or find their answers, instead of starting from nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeHeadStartTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private val gutendexPage =
        """{"results":[{"id":1342,"title":"Pride and Prejudice","authors":[{"name":"Austen, Jane"}]}]}"""

    private val fictionPage = """{"numFound":1,"docs":[{"key":"/works/OL1W","title":"Dune"}]}"""

    private fun repositoryWith(engine: MockEngine, now: () -> Long = { 0L }): RemoteBookRepository {
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return RemoteBookRepository(KtorOpenLibraryApi(client), KtorGutendexApi(client), client, now = now)
    }

    @Test
    fun `Home joins the request the splash started instead of sending its own`() = runBlocking {
        val requests = AtomicInteger()
        val received = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        val repository = repositoryWith(MockEngine {
            requests.incrementAndGet()
            received.complete(Unit)
            answer.await()
            respond(gutendexPage, HttpStatusCode.OK, jsonHeaders)
        })

        val splash = async { repository.getHomeBooks() }
        received.await()
        // Home asks while the splash's request is still out.
        val home = async(start = CoroutineStart.UNDISPATCHED) { repository.getHomeBooks() }
        answer.complete(Unit)

        val books = home.await()
        assertEquals("Pride and Prejudice", (books as AppResult.Success).data.single().title)
        assertEquals(splash.await(), books)
        assertEquals(1, requests.get())
    }

    @Test
    fun `a request outlives the splash that started it`() = runBlocking {
        val requests = AtomicInteger()
        val received = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        val repository = repositoryWith(MockEngine {
            requests.incrementAndGet()
            received.complete(Unit)
            answer.await()
            respond(fictionPage, HttpStatusCode.OK, jsonHeaders)
        })

        val splash = launch { repository.getBooksByCategory("fiction") }
        received.await()
        splash.cancel() // the splash has moved on to Home
        answer.complete(Unit)

        val shelf = repository.getBooksByCategory("fiction")
        assertEquals("Dune", (shelf as AppResult.Success).data.single().title)
        assertEquals(1, requests.get())
    }

    @Test
    fun `an answer is reused for ten minutes, then asked for again`() = runBlocking {
        val requests = AtomicInteger()
        var clock = 0L
        val repository = repositoryWith(
            MockEngine {
                requests.incrementAndGet()
                respond(fictionPage, HttpStatusCode.OK, jsonHeaders)
            },
            now = { clock },
        )

        repository.getBooksByCategory("fiction")
        clock += TEN_MINUTES - 1
        repository.getBooksByCategory("fiction")
        assertEquals(1, requests.get())

        clock += 1
        repository.getBooksByCategory("fiction")
        assertEquals(2, requests.get())
    }

    @Test
    fun `a list that failed is not kept, so trying again asks again`() = runBlocking {
        val requests = AtomicInteger()
        val repository = repositoryWith(MockEngine {
            if (requests.incrementAndGet() == 1) respond("", HttpStatusCode.BadGateway)
            else respond(gutendexPage, HttpStatusCode.OK, jsonHeaders)
        })

        assertTrue(repository.getHomeBooks() is AppResult.Error)
        assertTrue(repository.getHomeBooks() is AppResult.Success)
        assertEquals(2, requests.get())
    }

    @Test
    fun `the splash starts Home's catalogue and does not wait for it`() = runTest(dispatcher) {
        val catalogue = SilentCatalogue()
        val splash = SplashViewModel(
            GetCurrentUserUseCase(NoSession),
            FakeLocalDataSource(),
            WarmUpHomeCatalogueUseCase(catalogue),
        )

        runCurrent()
        assertEquals(listOf("picked for you", "fiction", "fantasy", "science-fiction"), catalogue.asked)

        // The catalogue never answers, and the splash leaves on time all the same.
        advanceTimeBy(SPLASH_MILLIS + 1)
        assertEquals(listOf<SplashEffect>(SplashEffect.NavigateToOnboarding), splash.effects.replayCache)
    }

    /** Takes every ask and answers none of them. */
    private class SilentCatalogue : BookRepository {
        val asked = mutableListOf<String>()

        override suspend fun getHomeBooks(): AppResult<List<Book>> {
            asked += "picked for you"
            awaitCancellation()
        }

        override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> {
            asked += categoryId
            awaitCancellation()
        }

        override suspend fun getCategories(): AppResult<List<Category>> = AppResult.Success(
            listOf("fiction", "fantasy", "science-fiction", "history").map { Category(id = it, name = it) }
        )

        override suspend fun searchBooks(query: String): AppResult<List<Book>> = error("unused")
        override suspend fun getBookDetails(bookId: String): AppResult<Book> = error("unused")
        override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> = error("unused")
        override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> = error("unused")
        override suspend fun getBookText(textUrl: String): AppResult<String> = error("unused")
    }

    private object NoSession : AuthRepository {
        override suspend fun getCurrentUser(): AppResult<User?> = AppResult.Success(null)
        override suspend fun login(email: String, password: String): AppResult<User> = AppResult.Error(AppError.Unauthorized)
        override suspend fun signUp(name: String, email: String, password: String): AppResult<User> =
            AppResult.Error(AppError.Unauthorized)
        override suspend fun signInWithGoogle(idToken: String): AppResult<User> = AppResult.Error(AppError.Unauthorized)
        override suspend fun verifyEmail(email: String, code: String): AppResult<Unit> = error("unused")
        override suspend fun resendVerificationCode(email: String): AppResult<Unit> = error("unused")
        override suspend fun requestPasswordReset(email: String): AppResult<Unit> = error("unused")
        override suspend fun resetPassword(email: String, code: String, newPassword: String): AppResult<Unit> =
            error("unused")
        override suspend fun logout(): AppResult<Unit> = error("unused")
        override suspend fun deleteAccount(): AppResult<Unit> = error("unused")
    }

    private companion object {
        const val TEN_MINUTES = 10 * 60_000L
        const val SPLASH_MILLIS = 1600L
    }
}
