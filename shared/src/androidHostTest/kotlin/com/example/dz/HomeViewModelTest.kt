package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.KtorGutendexApi
import com.example.dz.data.remote.api.KtorOpenLibraryApi
import com.example.dz.data.repository.LocalHomeCatalogueRepository
import com.example.dz.data.repository.RemoteBookRepository
import com.example.dz.data.repository.UserRepositoryImpl
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category
import com.example.dz.domain.model.HomeCatalogue
import com.example.dz.domain.model.HomeCatalogueShelf
import com.example.dz.domain.model.LibraryBook
import com.example.dz.domain.model.ReadingGoal
import com.example.dz.domain.model.ReadingProgress
import com.example.dz.domain.repository.BookRepository
import com.example.dz.domain.repository.GoalRepository
import com.example.dz.domain.repository.HomeCatalogueRepository
import com.example.dz.domain.repository.LibraryRepository
import com.example.dz.domain.usecase.book.GetBooksByCategoryUseCase
import com.example.dz.domain.usecase.book.GetCategoriesUseCase
import com.example.dz.domain.usecase.book.GetHomeBooksUseCase
import com.example.dz.domain.usecase.goal.GetReadingGoalUseCase
import com.example.dz.domain.usecase.library.GetContinueReadingUseCase
import com.example.dz.domain.usecase.library.GetLibraryBooksUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.home.HomeEffect
import com.example.dz.presentation.home.HomeEvent
import com.example.dz.presentation.home.HomeViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Home fills in a section at a time. Its catalogue comes from free public services that can take
 * tens of seconds or not answer at all, so nothing on Home waits for the slowest of them, and the
 * catalogue last shown on this device stands in until the fresh one lands.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val fiction = Category("fiction", "Fiction")
    private val fantasy = Category("fantasy", "Fantasy")
    private val scienceFiction = Category("science-fiction", "Science Fiction")

    private fun book(id: String) = Book(
        id = id,
        title = "Book $id",
        description = "A long blurb about $id",
        categories = listOf(Category("subject-$id", "Subject of $id")),
    )

    /** A catalogue whose every answer can be held back by a gate, as a slow service would. */
    private class Catalogue(
        var homeBooks: AppResult<List<Book>>,
        val shelves: MutableMap<String, AppResult<List<Book>>> = mutableMapOf(),
        val categories: List<Category>,
    ) : BookRepository {
        var homeBooksGate: CompletableDeferred<Unit>? = null
        val shelfGates = mutableMapOf<String, CompletableDeferred<Unit>>()
        var homeBookCalls = 0

        override suspend fun getHomeBooks(): AppResult<List<Book>> {
            homeBookCalls++
            homeBooksGate?.await()
            return homeBooks
        }

        override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> {
            shelfGates[categoryId]?.await()
            return shelves[categoryId] ?: AppResult.Success(emptyList())
        }

        override suspend fun getCategories(): AppResult<List<Category>> = AppResult.Success(categories)
        override suspend fun searchBooks(query: String): AppResult<List<Book>> = error("unused")
        override suspend fun getBookDetails(bookId: String): AppResult<Book> = error("unused")
        override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> = error("unused")
        override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> = error("unused")
        override suspend fun getBookText(textUrl: String): AppResult<String> = error("unused")
    }

    private class SavedCatalogue(var catalogue: HomeCatalogue? = null) : HomeCatalogueRepository {
        var saves = 0
        override suspend fun saved(): HomeCatalogue? = catalogue
        override suspend fun save(catalogue: HomeCatalogue) {
            saves++
            this.catalogue = catalogue
        }
    }

    /**
     * The reading shelf. [saved] is what this device holds; the full reads answer [fromServer]
     * instead, once [serverGate] lets them, as a sync with a sleeping server would.
     */
    private class Shelf(
        var saved: LibraryBook? = null,
        var fromServer: AppResult<LibraryBook?> = AppResult.Success(saved),
    ) : LibraryRepository {
        var serverGate: CompletableDeferred<Unit>? = null

        /** The rest of the library, in the order it was added. */
        var others: List<LibraryBook> = emptyList()

        override suspend fun add(book: Book): AppResult<Unit> = error("unused")
        override suspend fun getLibraryBooks(): AppResult<List<LibraryBook>> =
            when (val current = getContinueReading()) {
                is AppResult.Success -> AppResult.Success(listOfNotNull(current.data) + others)
                is AppResult.Error -> current
            }
        override suspend fun getContinueReading(): AppResult<LibraryBook?> {
            serverGate?.await()
            return fromServer
        }
        override suspend fun getSavedLibraryBooks(): AppResult<List<LibraryBook>> = AppResult.Success(listOfNotNull(saved) + others)
        override suspend fun getSavedContinueReading(): AppResult<LibraryBook?> = AppResult.Success(saved)
        override suspend fun updateReadingProgress(bookId: String, progressPercent: Int): AppResult<ReadingProgress> =
            error("unused")
    }

    private object Goals : GoalRepository {
        override suspend fun getGoal(targetMinutes: Int): AppResult<ReadingGoal> =
            AppResult.Success(ReadingGoal(minutesToday = 0, targetMinutes = targetMinutes))
        override suspend fun recordSession(bookId: String, seconds: Long): AppResult<Unit> = AppResult.Success(Unit)
    }

    private fun viewModel(catalogue: Catalogue, saved: SavedCatalogue, shelf: Shelf = Shelf()): HomeViewModel {
        val local = FakeLocalDataSource().apply {
            saveUserSession("u1", "Amelia Hart", "amelia@hart.co", "access", "refresh", true)
        }
        val users = UserRepositoryImpl(local)
        return HomeViewModel(
            getHomeBooks = GetHomeBooksUseCase(catalogue),
            getContinueReading = GetContinueReadingUseCase(shelf),
            getProfile = GetProfileUseCase(users),
            getFriends = GetFriendsUseCase(FakeSocialRepository()),
            getLibraryBooks = GetLibraryBooksUseCase(shelf),
            getCategories = GetCategoriesUseCase(catalogue),
            getReadingGoal = GetReadingGoalUseCase(Goals, users),
            getBooksByCategory = GetBooksByCategoryUseCase(catalogue),
            savedCatalogue = saved,
        )
    }

    private fun catalogue() = Catalogue(
        homeBooks = AppResult.Success(listOf(book("g1"), book("g2"), book("g3"))),
        shelves = mutableMapOf(
            fiction.id to AppResult.Success(listOf(book("f1"))),
            fantasy.id to AppResult.Success(listOf(book("fa1"))),
            scienceFiction.id to AppResult.Success(listOf(book("sf1"))),
        ),
        categories = listOf(fiction, fantasy, scienceFiction, Category("history", "History")),
    )

    @Test
    fun `Keep going shows the saved book before the server answers, then takes the server's`() = runTest(dispatcher) {
        val moby = Book(id = "gutenberg-2701", title = "Moby Dick")
        val shelf = Shelf(
            saved = LibraryBook(moby, progressPercent = 1),
            fromServer = AppResult.Success(LibraryBook(moby, progressPercent = 40)),
        ).apply { serverGate = CompletableDeferred() }
        val vm = viewModel(catalogue(), SavedCatalogue(), shelf)
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.continueReading?.progressPercent, "the server has not answered")

        shelf.serverGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(40, vm.uiState.value.continueReading?.progressPercent, "read 40% on another phone")
    }

    @Test
    fun `Your shelf puts the book read most recently first, then books never read`() = runTest(dispatcher) {
        fun book(id: String, readAt: Long?) =
            LibraryBook(Book(id = id, title = id), progressPercent = 30, lastReadAt = readAt)
        val shelf = Shelf(saved = book("reading-now", readAt = 500)).apply {
            // Added newest first, the way the library lists them.
            others = listOf(book("added-last", readAt = 100), book("never-timed", readAt = null),
                book("read-yesterday", readAt = 300), book("finished", readAt = 400).copy(progressPercent = 100))
        }
        val vm = viewModel(catalogue(), SavedCatalogue(), shelf)
        advanceUntilIdle()

        assertEquals("reading-now", vm.uiState.value.continueReading?.book?.id)
        assertEquals(listOf("read-yesterday", "added-last", "never-timed"), vm.uiState.value.shelf.map { it.book.id })
    }

    @Test
    fun `a server that cannot be reached leaves the saved Keep going card in place`() = runTest(dispatcher) {
        val moby = LibraryBook(Book(id = "gutenberg-2701", title = "Moby Dick"), progressPercent = 12)
        val shelf = Shelf(saved = moby, fromServer = AppResult.Error(AppError.Timeout))
        val vm = viewModel(catalogue(), SavedCatalogue(), shelf)
        advanceUntilIdle()

        assertEquals(moby, vm.uiState.value.continueReading)
    }

    @Test
    fun `Picked for you shows without waiting for a slow genre shelf`() = runTest(dispatcher) {
        val catalogue = catalogue().apply { shelfGates[fiction.id] = CompletableDeferred() }
        val vm = viewModel(catalogue, SavedCatalogue())
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(listOf("g1", "g2", "g3"), state.books.map { it.id })
        assertEquals("g2", state.editorsPick?.id)
        assertEquals("Amelia", state.userName)
        assertNotNull(state.goal)
        assertEquals(listOf(fantasy.id, scienceFiction.id), state.categoryShelves.map { it.category.id })
        assertTrue(state.isLoading, "fiction is still out")

        catalogue.shelfGates.getValue(fiction.id).complete(Unit)
        advanceUntilIdle()

        assertEquals(
            listOf(fiction.id, fantasy.id, scienceFiction.id),
            vm.uiState.value.categoryShelves.map { it.category.id },
            "a late shelf takes its genre's place, not the end",
        )
        assertEquals(false, vm.uiState.value.isLoading)
    }

    @Test
    fun `the saved catalogue shows before the catalogues answer, then gives way to the fresh one`() = runTest(dispatcher) {
        val saved = SavedCatalogue(
            HomeCatalogue(
                books = listOf(book("old1"), book("old2")),
                shelves = listOf(HomeCatalogueShelf(fantasy, listOf(book("old-fa")))),
            )
        )
        val catalogue = catalogue().apply { homeBooksGate = CompletableDeferred() }
        catalogue.shelfGates[fantasy.id] = CompletableDeferred()
        val vm = viewModel(catalogue, saved)
        advanceUntilIdle()

        assertEquals(listOf("old1", "old2"), vm.uiState.value.books.map { it.id })
        assertEquals("old2", vm.uiState.value.editorsPick?.id)
        assertEquals(
            listOf("old-fa"),
            vm.uiState.value.categoryShelves.first { it.category.id == fantasy.id }.books.map { it.id },
        )

        catalogue.homeBooksGate!!.complete(Unit)
        catalogue.shelfGates.getValue(fantasy.id).complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("g1", "g2", "g3"), vm.uiState.value.books.map { it.id })
        assertEquals(
            listOf("fa1"),
            vm.uiState.value.categoryShelves.first { it.category.id == fantasy.id }.books.map { it.id },
        )
        assertEquals(1, saved.saves)
        assertEquals(listOf("g1", "g2", "g3"), saved.catalogue!!.books.map { it.id })
        assertEquals(3, saved.catalogue!!.shelves.size)
    }

    @Test
    fun `only what Home shows is saved`() = runTest(dispatcher) {
        val saved = SavedCatalogue()
        val catalogue = catalogue().apply { homeBooks = AppResult.Success((1..32).map { book("g$it") }) }
        viewModel(catalogue, saved)
        advanceUntilIdle()

        assertEquals((1..9).map { "g$it" }, saved.catalogue!!.books.map { it.id }, "Picked for you's 7 and New this week's 2")
    }

    @Test
    fun `a failed refresh keeps the saved catalogue and raises no error`() = runTest(dispatcher) {
        val saved = SavedCatalogue(HomeCatalogue(books = listOf(book("old1"))))
        val catalogue = catalogue().apply {
            homeBooks = AppResult.Error(AppError.Timeout)
            shelves.keys.toList().forEach { shelves[it] = AppResult.Error(AppError.Timeout) }
        }
        val vm = viewModel(catalogue, saved)
        advanceUntilIdle()

        assertEquals(listOf("old1"), vm.uiState.value.books.map { it.id })
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(0, saved.saves, "nothing fresh, so nothing to save")
    }

    @Test
    fun `with nothing loaded and nothing saved, Home offers to try again`() = runTest(dispatcher) {
        val catalogue = catalogue().apply {
            homeBooks = AppResult.Error(AppError.Timeout)
            shelves.keys.toList().forEach { shelves[it] = AppResult.Error(AppError.Timeout) }
        }
        val vm = viewModel(catalogue, SavedCatalogue())
        advanceUntilIdle()

        assertTrue(vm.uiState.value.books.isEmpty())
        assertNotNull(vm.uiState.value.errorMessage)
        assertNotNull(vm.uiState.value.goal, "the on-device sections do not wait on the catalogue")

        catalogue.homeBooks = AppResult.Success(listOf(book("g1")))
        vm.onEvent(HomeEvent.RetryClicked)
        advanceUntilIdle()

        assertEquals(listOf("g1"), vm.uiState.value.books.map { it.id })
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(2, catalogue.homeBookCalls)
    }

    @Test
    fun `tapping a friend's row opens the chat, and tapping their avatar opens the profile`() = runTest(dispatcher) {
        val vm = viewModel(catalogue(), SavedCatalogue())
        advanceUntilIdle()

        vm.onEvent(HomeEvent.FriendClicked("maya"))
        assertEquals(HomeEffect.NavigateToChat("maya"), vm.effects.first())

        vm.onEvent(HomeEvent.FriendAvatarClicked("maya"))
        assertEquals(HomeEffect.NavigateToFriendDetail("maya"), vm.effects.first())
    }

    @Test
    fun `coming back to Home does not ask the catalogue again`() = runTest(dispatcher) {
        val catalogue = catalogue()
        val vm = viewModel(catalogue, SavedCatalogue())
        advanceUntilIdle()

        vm.onEvent(HomeEvent.Resumed)
        advanceUntilIdle()

        assertEquals(1, catalogue.homeBookCalls)
    }

    @Test
    fun `a catalogue that never answers is a timeout, not a wait`() = runBlocking {
        val client = HttpClient(MockEngine { awaitCancellation() })
        val repository = RemoteBookRepository(
            openLibraryApi = KtorOpenLibraryApi(client),
            gutendexApi = KtorGutendexApi(client),
            httpClient = client,
            catalogueTimeoutMillis = 100,
        )

        assertEquals(AppResult.Error(AppError.Timeout), repository.getHomeBooks())
        assertEquals(AppResult.Error(AppError.Timeout), repository.getBooksByCategory("fiction"))
    }

    @Test
    fun `the saved catalogue drops descriptions and subjects and survives a read`() = runBlocking {
        val local = FakeLocalDataSource()
        val repository = LocalHomeCatalogueRepository(local, Dispatchers.Unconfined)
        assertNull(repository.saved())

        repository.save(
            HomeCatalogue(
                books = listOf(book("g1")),
                shelves = listOf(HomeCatalogueShelf(fiction, listOf(book("f1")))),
            )
        )

        val read = repository.saved()!!
        assertEquals("g1", read.books.single().id)
        assertNull(read.books.single().description)
        assertTrue(read.books.single().categories.isEmpty())
        assertNull(read.shelves.single().books.single().description)
        assertEquals(fiction, read.shelves.single().category)

        local.saveSetting("home_catalogue", "{not json")
        assertNull(repository.saved(), "an unreadable save is only a slower launch")
    }
}
