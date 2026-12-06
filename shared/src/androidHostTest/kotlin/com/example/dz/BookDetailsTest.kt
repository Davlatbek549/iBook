package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.KtorGutendexApi
import com.example.dz.data.remote.api.KtorOpenLibraryApi
import com.example.dz.data.repository.RemoteBookRepository
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookOffer
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.BookSale
import com.example.dz.domain.model.Category
import com.example.dz.domain.model.DownloadedContent
import com.example.dz.domain.model.LibraryBook
import com.example.dz.domain.model.PremiumMembership
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.ReadingProgress
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.repository.BookRepository
import com.example.dz.domain.repository.DownloadRepository
import com.example.dz.domain.repository.LibraryRepository
import com.example.dz.domain.repository.MembershipRepository
import com.example.dz.domain.repository.PurchaseRepository
import com.example.dz.domain.usecase.book.DownloadBookUseCase
import com.example.dz.domain.usecase.book.GetBookDetailsUseCase
import com.example.dz.domain.usecase.book.GetBooksByCategoryUseCase
import com.example.dz.domain.usecase.library.AddToLibraryUseCase
import com.example.dz.domain.usecase.library.GetLibraryBooksUseCase
import com.example.dz.presentation.book.pre_purchase.PrePurchaseEvent
import com.example.dz.presentation.book.pre_purchase.PrePurchaseViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A book's own record: asked for once however many screens want it, and when the catalogue cannot
 * give it, the book page says so instead of showing a book with no title.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookDetailsTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun repositoryWith(engine: MockEngine): RemoteBookRepository {
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return RemoteBookRepository(KtorOpenLibraryApi(client), KtorGutendexApi(client), client)
    }

    private val prideAndPrejudice =
        """{"id":1342,"title":"Pride and Prejudice","authors":[{"name":"Austen, Jane"}],"download_count":208000}"""

    @Test
    fun `a book the book page, Buy and the reader each ask for is fetched once`() = runBlocking {
        var requests = 0
        val repository = repositoryWith(MockEngine {
            requests++
            respond(prideAndPrejudice, HttpStatusCode.OK, jsonHeaders)
        })

        val first = repository.getBookDetails("gutenberg-1342")
        val second = repository.getBookDetails("gutenberg-1342")
        val third = repository.getBookDetails("gutenberg-1342")

        assertEquals(1, requests)
        assertEquals("Pride and Prejudice", (first as AppResult.Success).data.title)
        assertEquals(first, second)
        assertEquals(first, third)
    }

    @Test
    fun `a failed answer is not kept, so trying again asks again`() = runBlocking {
        var requests = 0
        val repository = repositoryWith(MockEngine {
            requests++
            if (requests == 1) respond("", HttpStatusCode.BadGateway)
            else respond(prideAndPrejudice, HttpStatusCode.OK, jsonHeaders)
        })

        assertTrue(repository.getBookDetails("gutenberg-1342") is AppResult.Error)
        assertTrue(repository.getBookDetails("gutenberg-1342") is AppResult.Success)
        assertEquals(2, requests)
    }

    @Test
    fun `a book that cannot be loaded says so and offers to try again`() = runTest(dispatcher) {
        val catalogue = Catalogue(AppResult.Error(AppError.Timeout))
        val viewModel = viewModel(catalogue)
        advanceUntilIdle()

        val failed = viewModel.uiState.value
        assertNotNull(failed.loadError, "the page says it could not load the book")
        assertEquals(false, failed.isLoading)
        assertEquals("", failed.title)

        catalogue.details = AppResult.Success(Book(id = BOOK_ID, title = "Pride and Prejudice"))
        viewModel.onEvent(PrePurchaseEvent.RetryClicked)
        advanceUntilIdle()

        val loaded = viewModel.uiState.value
        assertNull(loaded.loadError)
        assertEquals("Pride and Prejudice", loaded.title)
        assertEquals(2, catalogue.detailCalls)
    }

    @Test
    fun `a failed download keeps the book on the page`() = runTest(dispatcher) {
        val catalogue = Catalogue(AppResult.Success(Book(id = BOOK_ID, title = "Pride and Prejudice")))
        val viewModel = viewModel(catalogue, Downloads(fails = true))
        advanceUntilIdle()

        viewModel.onEvent(PrePurchaseEvent.DownloadClicked)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.loadError, "a download failing is not the book failing to load")
        assertNotNull(state.errorMessage)
        assertEquals("Pride and Prejudice", state.title)
    }

    private fun viewModel(catalogue: Catalogue, downloads: Downloads = Downloads()): PrePurchaseViewModel {
        val shelf = EmptyShelf()
        return PrePurchaseViewModel(
            bookId = BOOK_ID,
            getBookDetails = GetBookDetailsUseCase(catalogue),
            getBooksByCategory = GetBooksByCategoryUseCase(catalogue),
            downloadRepository = downloads,
            getLibraryBooks = GetLibraryBooksUseCase(shelf),
            downloadBook = DownloadBookUseCase(downloads),
            addToLibrary = AddToLibraryUseCase(shelf),
            purchases = FreeBooks,
            membership = NoMembership,
        )
    }

    private class Catalogue(var details: AppResult<Book>) : BookRepository {
        var detailCalls = 0
        override suspend fun getBookDetails(bookId: String): AppResult<Book> {
            detailCalls++
            return details
        }
        override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> = AppResult.Success(emptyList())
        override suspend fun getHomeBooks(): AppResult<List<Book>> = error("unused")
        override suspend fun getCategories(): AppResult<List<Category>> = error("unused")
        override suspend fun searchBooks(query: String): AppResult<List<Book>> = error("unused")
        override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> = error("unused")
        override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> = error("unused")
        override suspend fun getBookText(textUrl: String): AppResult<String> = error("unused")
    }

    private class Downloads(private val fails: Boolean = false) : DownloadRepository {
        override suspend fun downloadBook(bookId: String): AppResult<Unit> =
            if (fails) AppResult.Error(AppError.Network) else AppResult.Success(Unit)
        override suspend fun isDownloaded(bookId: String): Boolean = false
        override suspend fun deleteDownload(bookId: String): AppResult<Unit> = error("unused")
        override suspend fun getDownloadedContent(bookId: String): DownloadedContent? = error("unused")
    }

    private class EmptyShelf : LibraryRepository {
        override suspend fun getLibraryBooks(): AppResult<List<LibraryBook>> = AppResult.Success(emptyList())
        override suspend fun add(book: Book): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getContinueReading(): AppResult<LibraryBook?> = error("unused")
        override suspend fun updateReadingProgress(bookId: String, progressPercent: Int): AppResult<ReadingProgress> =
            error("unused")
    }

    private object FreeBooks : PurchaseRepository {
        override val store: StoreName? = null
        override suspend fun bookSale(bookId: String): AppResult<BookSale> =
            AppResult.Success(BookSale(price = null, owned = false))
        override suspend fun bookOffer(bookId: String): AppResult<BookOffer> = error("unused")
        override suspend fun buyBook(offer: BookOffer): PurchaseOutcome = error("unused")
        override suspend fun history(): AppResult<List<PurchaseRecord>> = error("unused")
        override suspend fun purchase(orderId: String): AppResult<PurchaseRecord> = error("unused")
        override suspend fun restore(): AppResult<Int> = error("unused")
    }

    private object NoMembership : MembershipRepository {
        override val store: StoreName? = null
        override suspend fun current(): AppResult<PremiumMembership?> = AppResult.Success(null)
        override suspend fun plans(): AppResult<List<StoreProduct>> = error("unused")
        override suspend fun subscribe(plan: StoreProduct): PurchaseOutcome = error("unused")
        override fun openStoreSettings(productId: String) = error("unused")
    }

    private companion object {
        const val BOOK_ID = "gutenberg-1342"
    }
}
