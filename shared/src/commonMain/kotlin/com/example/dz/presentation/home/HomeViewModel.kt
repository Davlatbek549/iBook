package com.example.dz.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.core.time.timeOfDay
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Category
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.HomeCatalogue
import com.example.dz.domain.model.HomeCatalogueShelf
import com.example.dz.domain.model.LibraryBook
import com.example.dz.domain.repository.HomeCatalogueRepository
import com.example.dz.domain.usecase.book.GetBooksByCategoryUseCase
import com.example.dz.domain.usecase.book.GetCategoriesUseCase
import com.example.dz.domain.usecase.book.GetHomeBooksUseCase
import com.example.dz.domain.usecase.goal.GetReadingGoalUseCase
import com.example.dz.domain.usecase.library.GetContinueReadingUseCase
import com.example.dz.domain.usecase.library.GetLibraryBooksUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val getHomeBooks: GetHomeBooksUseCase,
    private val getContinueReading: GetContinueReadingUseCase,
    private val getProfile: GetProfileUseCase,
    private val getFriends: GetFriendsUseCase,
    private val getLibraryBooks: GetLibraryBooksUseCase,
    private val getCategories: GetCategoriesUseCase,
    private val getReadingGoal: GetReadingGoalUseCase,
    private val getBooksByCategory: GetBooksByCategoryUseCase,
    private val savedCatalogue: HomeCatalogueRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<HomeEffect>()
    val effects = _effects.asSharedFlow()

    /** The on-device read: name, goal, the book in progress. */
    private var localJob: Job? = null

    /** The catalogue and friends, from the network. */
    private var catalogueJob: Job? = null

    init {
        load()
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.BookClicked -> emitEffect(HomeEffect.NavigateToBook(event.bookId))
            HomeEvent.KeepReadingClicked -> emitEffect(
                HomeEffect.NavigateToReading(_uiState.value.continueReading?.book?.id ?: DEFAULT_BOOK_ID)
            )
            HomeEvent.PresenceClicked -> emitEffect(HomeEffect.NavigateToFriends)
            is HomeEvent.FriendClicked -> emitEffect(HomeEffect.NavigateToChat(event.friendId))
            is HomeEvent.FriendAvatarClicked -> emitEffect(HomeEffect.NavigateToFriendDetail(event.friendId))
            HomeEvent.GoalClicked -> emitEffect(HomeEffect.NavigateToGoal)
            HomeEvent.Resumed -> refreshLocal()
            HomeEvent.RetryClicked -> load()
            is HomeEvent.CategoryClicked -> emitEffect(HomeEffect.NavigateToCategory(event.categoryId))
            HomeEvent.ProfileClicked -> emitEffect(HomeEffect.NavigateToProfile)
        }
    }

    /**
     * Fills Home a section at a time, each as soon as its own answer is in.
     *
     * It used to wait for every call before drawing any of them, which made Home as slow as its
     * slowest source: Picked for you comes from Gutendex in a tenth of a second, but sat behind
     * three Open Library genre searches that take 3 to 20 seconds, and behind a Gutendex that
     * sometimes does not answer at all. Now the on-device sections come first, the catalogue
     * this device last showed comes next (see [HomeCatalogueRepository]), and each fresh answer
     * replaces its own section when it lands. An answer that fails leaves what is there alone.
     *
     * The splash has usually asked for the catalogue already, so these asks join requests that
     * have had a head start, or find their answers waiting.
     */
    private fun load() {
        refreshLocal()
        catalogueJob?.cancel()
        catalogueJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            // The genre list is the app's own, so this answers at once; the shelves are named by it.
            val categories = (getCategories() as? AppResult.Success)?.data.orEmpty()
            _uiState.update { it.copy(categories = categories) }
            showSaved()

            var booksError: AppError? = null
            var shelvesError: AppError? = null
            var anythingFresh = false
            coroutineScope {
                launch { loadFriends() }
                launch {
                    when (val result = getHomeBooks()) {
                        is AppResult.Success -> {
                            anythingFresh = true
                            showBooks(result.data)
                        }
                        is AppResult.Error -> booksError = result.error
                    }
                }
                categories.take(HomeCatalogue.SHELF_COUNT).forEach { category ->
                    launch {
                        when (val result = getBooksByCategory(category.id)) {
                            is AppResult.Success -> {
                                anythingFresh = true
                                showShelf(category, result.data.take(SHELF_BOOK_COUNT))
                            }
                            is AppResult.Error -> shelvesError = result.error
                        }
                    }
                }
            }

            val shown = _uiState.value
            // Something to browse is better than an apology for what is missing, so the error is
            // only for a Home with no catalogue on it at all.
            val nothingToBrowse = shown.books.isEmpty() && shown.categoryShelves.isEmpty()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = (booksError ?: shelvesError)
                        ?.takeIf { nothingToBrowse }
                        ?.toPresentationMessage(),
                )
            }
            if (anythingFresh) savedCatalogue.save(shown.toCatalogue())
        }
    }

    /** The catalogue as this device last showed it, until the fresh one arrives. */
    private suspend fun showSaved() {
        val saved = savedCatalogue.saved() ?: return
        _uiState.update { state ->
            state.copy(
                books = state.books.ifEmpty { saved.books },
                editorsPick = state.editorsPick ?: editorsPickOf(saved.books),
                categoryShelves = state.categoryShelves.ifEmpty {
                    saved.shelves.map { CategoryShelf(it.category, it.books) }
                },
            )
        }
    }

    private fun showBooks(books: List<Book>) {
        _uiState.update { it.copy(books = books, editorsPick = editorsPickOf(books)) }
    }

    /**
     * Puts one genre's shelf in its place. Shelves keep the genres' order whichever answers
     * first, so a heading never moves to another shelf as the others arrive. A genre that comes
     * back empty is dropped rather than drawn as a headed void.
     */
    private fun showShelf(category: Category, books: List<Book>) {
        _uiState.update { state ->
            val others = state.categoryShelves.filterNot { it.category.id == category.id }
            val shelves = if (books.isEmpty()) others else others + CategoryShelf(category, books)
            state.copy(
                categoryShelves = shelves.sortedBy { shelf ->
                    state.categories.indexOfFirst { it.id == shelf.category.id }
                        .takeIf { it >= 0 } ?: Int.MAX_VALUE
                }
            )
        }
    }

    private suspend fun loadFriends() {
        // A presence figure that failed to load is a quieter Home, not an error worth showing.
        val friends = (getFriends() as? AppResult.Success)?.data ?: return
        _uiState.update {
            it.copy(
                friendsReading = friends.filter { friend -> friend.currentBook != null },
                presence = presenceOf(friends),
            )
        }
    }

    /**
     * Re-reads what reading changes, without going back to the catalogue.
     *
     * The view model outlives a trip into the reader, so `init` alone left Home showing the
     * minutes it loaded on first open: read for ten minutes, come back, and the goal ring still
     * said zero. A read already in flight answers a second ask, so opening Home does not run
     * the reading sync twice.
     */
    private fun refreshLocal() {
        if (localJob?.isActive == true) return
        localJob = viewModelScope.launch { readLocal() }
    }

    private suspend fun readLocal() = coroutineScope {
        // Home can sit open across noon or six; the greeting is re-read rather than left on
        // whichever one was true when the app opened.
        _uiState.update { it.copy(greeting = timeOfDay(currentEpochMillis())) }
        launch {
            // The session on this device, so cheap: a name or photo changed in Edit Profile
            // shows here as soon as Home is back on screen.
            val user = (getProfile() as? AppResult.Success)?.data?.user
            _uiState.update {
                it.copy(
                    userName = user?.name?.let(::firstNameOf) ?: it.userName,
                    userAvatarUrl = if (user != null) user.avatarUrl else it.userAvatarUrl,
                )
            }
        }
        launch {
            val goal = (getReadingGoal() as? AppResult.Success)?.data
            _uiState.update { it.copy(goal = goal ?: it.goal) }
        }
        launch {
            // What this device has saved goes up first. The full reads bring in the server's copy
            // before they answer. With the server asleep, the Keep going card used to take 23 s
            // to appear, although the book had been saved here all along.
            showReading(getContinueReading(waitForServer = false), getLibraryBooks(waitForServer = false))
            val continueReadingAsync = async { getContinueReading() }
            val libraryAsync = async { getLibraryBooks() }
            showReading(continueReadingAsync.await(), libraryAsync.await())
        }
    }

    /**
     * The Keep going card and the part-read shelf. A read that failed leaves what is shown in
     * place: the saved copy is better than an empty Home because the server could not be reached.
     */
    private fun showReading(current: AppResult<LibraryBook?>, library: AppResult<List<LibraryBook>>) {
        _uiState.update { state ->
            val continueReading = if (current is AppResult.Success) current.data else state.continueReading
            // Part-read books, minus whichever one the Keep going card already has. Showing the
            // same book twice, a card apart, reads as a bug rather than as emphasis. The one read
            // most recently comes first; books never read keep the library's order, at the end.
            val shelf = ((library as? AppResult.Success)?.data ?: state.shelf)
                .filter { it.progressPercent in 1..99 && it.book.id != continueReading?.book?.id }
                .sortedByDescending { it.lastReadAt ?: Long.MIN_VALUE }
            state.copy(continueReading = continueReading, shelf = shelf)
        }
    }

    /**
     * The design's card reads "1,284 reading right now · Patricia is one of them" — an app-wide
     * presence figure. No endpoint serves one, so this counts the friends the app can see in a
     * book right now instead. Same card, a number the app can stand behind; swap the source when
     * there is a real presence feed.
     */
    private fun presenceOf(friends: List<Friend>): HomePresence? {
        val reading = friends.filter { it.isOnline && it.currentBook != null }
        val first = reading.firstOrNull() ?: return null
        return HomePresence(
            readerCount = reading.size,
            firstName = first.name.trim().substringBefore(' '),
        )
    }

    private fun emitEffect(effect: HomeEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }

    private companion object {
        const val DEFAULT_BOOK_ID = "current-book"
        const val SHELF_BOOK_COUNT = 10
    }
}

/**
 * Greeted by first name, as the design is: a full name is a heading that truncates
 * ("Davlatbek Ma…") where a first name fits and reads like a greeting.
 */
private fun firstNameOf(name: String): String? = name.trim().substringBefore(' ').takeIf { it.isNotEmpty() }

/**
 * The shelf carousel already leads with the first title, so the hero takes the one after it
 * rather than showing the same cover twice.
 */
private fun editorsPickOf(books: List<Book>): Book? = books.getOrNull(1) ?: books.firstOrNull()

/** What Home shows of the catalogue, and no more: Picked for you, then New this week. */
private fun HomeUiState.toCatalogue() = HomeCatalogue(
    books = books.take(PICKED_FOR_YOU_LIMIT + NEW_THIS_WEEK_LIMIT),
    shelves = categoryShelves.map { HomeCatalogueShelf(it.category, it.books) },
)
