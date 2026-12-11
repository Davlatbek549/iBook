package com.example.dz.data.repository

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.data.mapper.BookMapper
import com.example.dz.data.remote.api.GutendexApi
import com.example.dz.data.remote.api.HttpTimeouts
import com.example.dz.data.remote.api.KtorGutendexApi
import com.example.dz.data.remote.api.KtorOpenLibraryApi
import com.example.dz.data.remote.api.OpenLibraryApi
import com.example.dz.data.remote.api.createRemoteHttpClient
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category
import com.example.dz.domain.repository.BookRepository
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

class RemoteBookRepository(
    private val openLibraryApi: OpenLibraryApi,
    private val gutendexApi: GutendexApi,
    private val httpClient: HttpClient,
    /** How long a catalogue answer is waited for; see [HttpTimeouts.CATALOGUE_MILLIS]. */
    private val catalogueTimeoutMillis: Long = HttpTimeouts.CATALOGUE_MILLIS,
    /** Where shared catalogue requests run, so one outlives the screen that started it. */
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    now: () -> Long = ::currentEpochMillis,
) : BookRepository {
    /**
     * Home's lists, asked once and shared. The splash asks for them as the app opens and leaves
     * without waiting, so by the time Home asks, the answer is in or on its way. Kept for
     * [CATALOGUE_LIST_KEPT_MILLIS], long enough to see a new reader through onboarding and
     * sign-in to Home.
     */
    private val homeBooks = SharedAnswers<Unit, List<Book>>(scope, CATALOGUE_LIST_KEPT_MILLIS, now)
    private val categoryBooks = SharedAnswers<String, List<Book>>(scope, CATALOGUE_LIST_KEPT_MILLIS, now)

    override suspend fun searchBooks(query: String): AppResult<List<Book>> =
        runCatalogue {
            val openLibraryBooks = openLibraryApi.searchBooks(query).docs
                .map(BookMapper::fromOpenLibraryBook)
                .filter { it.title.isNotBlank() }

            if (openLibraryBooks.isNotEmpty()) {
                openLibraryBooks
            } else {
                gutendexApi.searchBooks(query).results
                    .map(BookMapper::fromGutendexBook)
                    .filter { it.title.isNotBlank() }
            }
        }

    override suspend fun getHomeBooks(): AppResult<List<Book>> =
        homeBooks.get(Unit) {
            runCatalogue {
                gutendexApi.getBooks().results
                    .map(BookMapper::fromGutendexBook)
                    .filter { it.title.isNotBlank() }
            }
        }

    override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> =
        categoryBooks.get(categoryId) {
            runCatalogue {
                openLibraryApi.searchBooksBySubject(categoryId).docs
                    .map(BookMapper::fromOpenLibraryBook)
                    .filter { it.title.isNotBlank() }
            }
        }

    /**
     * Books already looked up since the app started, newest last.
     *
     * One book is asked for several times in a row: its page, then Buy, then the reader, each on
     * its own. A catalogue record does not change from one minute to the next, and asking again
     * only adds another wait, and when the catalogue has stalled, another [catalogueTimeoutMillis]
     * before "try again". Only answers are kept, never failures, so trying again still asks.
     */
    private val details = mutableMapOf<String, Book>()
    private val detailsLock = Mutex()

    override suspend fun getBookDetails(bookId: String): AppResult<Book> {
        detailsLock.withLock { details[bookId] }?.let { return AppResult.Success(it) }
        val result = fetchBookDetails(bookId)
        if (result is AppResult.Success) {
            detailsLock.withLock {
                details.remove(bookId)
                details[bookId] = result.data
                if (details.size > DETAILS_KEPT) details.remove(details.keys.first())
            }
        }
        return result
    }

    private suspend fun fetchBookDetails(bookId: String): AppResult<Book> =
        runCatalogue {
            if (bookId.startsWith(GUTENDEX_PREFIX)) {
                BookMapper.fromGutendexBook(gutendexApi.getBook(bookId))
            } else {
                val workId = BookMapper.openLibraryWorkIdFromDomainId(bookId)
                val work = BookMapper.fromOpenLibraryWork(openLibraryApi.getWork(workId))
                // The numbers live on search, not on the work record, so the detail asks twice.
                // A failure here costs the rating and the page count, not the book.
                val searchRow = runCatching {
                    openLibraryApi.searchByWorkKey(workId).docs.firstOrNull()
                        ?.let(BookMapper::fromOpenLibraryBook)
                }.getOrNull()
                BookMapper.mergeOpenLibrary(work, searchRow)
            }
        }

    override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> =
        runCatalogue {
            // Gutenberg has no ratings to ask for, so it is not asked.
            if (bookId.startsWith(GUTENDEX_PREFIX)) {
                null
            } else {
                val workId = BookMapper.openLibraryWorkIdFromDomainId(bookId)
                BookMapper.fromOpenLibraryRatings(openLibraryApi.getWorkRatings(workId))
            }
        }

    override suspend fun getCategories(): AppResult<List<Category>> =
        AppResult.Success(defaultCategories)

    // Asks for a single book: `numFound` is counted across the whole subject whatever the page
    // size, so fetching twenty covers to read one number would be twenty covers of waste.
    override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> =
        runCatalogue {
            openLibraryApi.searchBooksBySubject(categoryId, limit = 1).numFound ?: 0
        }

    // Gutenberg text URLs 302-redirect to a plain http:// mirror. Ktor won't follow an
    // https -> http downgrade (and both platforms block cleartext requests anyway), so the 302
    // page itself would be served as the book text. Follow redirects by hand, forcing https.
    override suspend fun getBookText(textUrl: String): AppResult<String> =
        runRemote {
            var url = httpsUrl(textUrl)
            var body: String? = null
            var hops = 0
            while (body == null) {
                val response = httpClient.get(url)
                val location = response.headers[HttpHeaders.Location]
                if (response.status.value in 300..399 && location != null) {
                    check(++hops <= MAX_TEXT_REDIRECTS) {
                        "Too many redirects fetching book text from $textUrl"
                    }
                    url = nextRedirectUrl(current = url, location = location)
                } else {
                    check(response.status.isSuccess()) {
                        "HTTP ${response.status.value} fetching book text from $url"
                    }
                    body = response.bodyAsText()
                }
            }
            body
        }

    private fun httpsUrl(url: String): String =
        if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url

    private fun nextRedirectUrl(current: String, location: String): String =
        URLBuilder(current).apply {
            takeFrom(location)
            if (protocol == URLProtocol.HTTP) protocol = URLProtocol.HTTPS
        }.buildString()

    /**
     * A call to a catalogue, cut off after [catalogueTimeoutMillis]. Book text is not one of these:
     * a whole novel over a slow connection can rightly take longer.
     */
    private suspend fun <T> runCatalogue(block: suspend () -> T): AppResult<T> =
        runRemote { withTimeout(catalogueTimeoutMillis) { block() } }

    private suspend fun <T> runRemote(block: suspend () -> T): AppResult<T> =
        try {
            AppResult.Success(block())
        } catch (error: TimeoutCancellationException) {
            // A catalogue that did not answer in time, which is not the reader's connection.
            AppResult.Error(AppError.Timeout)
        } catch (error: HttpRequestTimeoutException) {
            AppResult.Error(AppError.Timeout)
        } catch (error: ResponseException) {
            AppResult.Error(
                when (error.response.status.value) {
                    401, 403 -> AppError.Unauthorized
                    404 -> AppError.NotFound
                    else -> AppError.Network
                }
            )
        } catch (error: Throwable) {
            AppResult.Error(AppError.Network)
        }

    companion object {
        private const val GUTENDEX_PREFIX = "gutenberg-"
        private const val MAX_TEXT_REDIRECTS = 5

        /** Book records kept by [getBookDetails]: a long browse, at a few kilobytes each. */
        private const val DETAILS_KEPT = 50

        /** The catalogues' lists change by the day at most; ten minutes of the same one is fine. */
        private const val CATALOGUE_LIST_KEPT_MILLIS = 10 * 60_000L

        /**
         * The genres the app browses by. The first three open Home's genre shelves, so new ones go
         * on the end rather than ahead of them.
         *
         * Everything from Gothic on was added for Browse: its tiles and its mood row name genres —
         * Gothic, Nature, Poetry, Cooking — the original seven did not cover.
         */
        private val defaultCategories = listOf(
            Category(id = "fiction", name = "Fiction"),
            Category(id = "fantasy", name = "Fantasy"),
            Category(id = "science-fiction", name = "Science Fiction"),
            Category(id = "history", name = "History"),
            Category(id = "biography", name = "Biography"),
            Category(id = "self-help", name = "Self Help"),
            Category(id = "business", name = "Business"),
            Category(id = "gothic-fiction", name = "Gothic"),
            Category(id = "horror", name = "Horror"),
            Category(id = "mystery", name = "Mystery"),
            Category(id = "romance", name = "Romance"),
            Category(id = "adventure", name = "Adventure"),
            Category(id = "poetry", name = "Poetry"),
            Category(id = "short-stories", name = "Short Stories"),
            Category(id = "nature", name = "Nature"),
            Category(id = "cooking", name = "Cooking")
        )

        fun create(httpClient: HttpClient = createRemoteHttpClient()): RemoteBookRepository =
            RemoteBookRepository(
                openLibraryApi = KtorOpenLibraryApi(httpClient),
                gutendexApi = KtorGutendexApi(httpClient),
                httpClient = httpClient
            )
    }
}
