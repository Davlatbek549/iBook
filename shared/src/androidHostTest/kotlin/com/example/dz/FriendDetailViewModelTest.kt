package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Author
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Friend
import com.example.dz.domain.usecase.social.GetFriendDetailsUseCase
import com.example.dz.presentation.social.friend_detail.FriendDetailEffect
import com.example.dz.presentation.social.friend_detail.FriendDetailEvent
import com.example.dz.presentation.social.friend_detail.FriendDetailUiState
import com.example.dz.presentation.social.friend_detail.FriendDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FriendDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val maya = Friend(
        id = "maya", name = "Maya Okonjo",
        currentBook = Book("b1", "Snow Country", authors = listOf(Author("k", "Yasunari Kawabata"))),
        currentBookProgressPercent = 37,
    )

    @Test
    fun `a fresh state claims nothing about the friend`() {
        // What the old defaults showed before any load: 31 books, a 58-day streak, 55% through.
        val blank = FriendDetailUiState()
        assertNull(blank.currentBookProgressPercent)
        assertFalse(blank.isLoaded)
    }

    @Test
    fun `progress is the server's, not a default`() = runTest(dispatcher) {
        val vm = FriendDetailViewModel("maya", GetFriendDetailsUseCase(FakeSocialRepository(AppResult.Success(listOf(maya)))))
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isLoaded)
        assertEquals("Snow Country", state.currentBookTitle)
        assertEquals("Yasunari Kawabata", state.currentBookAuthor)
        assertEquals(37, state.currentBookProgressPercent)
    }

    @Test
    fun `a friend reading nothing has no progress at all`() = runTest(dispatcher) {
        val sena = Friend("sena", "Sena Aydin")
        val vm = FriendDetailViewModel("sena", GetFriendDetailsUseCase(FakeSocialRepository(AppResult.Success(listOf(sena)))))
        advanceUntilIdle()

        assertNull(vm.uiState.value.currentBookTitle)
        assertNull(vm.uiState.value.currentBookProgressPercent)
    }

    @Test
    fun `a failed load says so, and retry loads again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Error(AppError.Timeout))
        val vm = FriendDetailViewModel("maya", GetFriendDetailsUseCase(social))
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoaded)

        social.friends = AppResult.Success(listOf(maya))
        vm.onEvent(FriendDetailEvent.RetryClicked)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isLoaded)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `message opens the thread with this friend`() = runTest(dispatcher) {
        val vm = FriendDetailViewModel("maya", GetFriendDetailsUseCase(FakeSocialRepository(AppResult.Success(listOf(maya)))))
        vm.onEvent(FriendDetailEvent.MessageClicked)
        assertEquals(FriendDetailEffect.NavigateToChat("maya"), vm.effects.first())
    }
}
