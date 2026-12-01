package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Friend
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.presentation.social.friends.FriendListEvent
import com.example.dz.presentation.social.friends.FriendListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FriendListViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val maya = Friend(
        id = "maya", name = "Maya Okonjo",
        currentBook = Book("b1", "Snow Country"), currentBookProgressPercent = 55,
        lastReadAt = Instant.parse("2026-12-01T09:15:30Z"),
    )
    private val jonas = Friend(id = "jonas", name = "Jonas Vlk", currentBook = Book("b2", "Mexican Gothic"), currentBookProgressPercent = 9)
    private val sena = Friend(id = "sena", name = "Sena Aydin")

    @Test
    fun `friends split on whether the server sent a current book`() = runTest(dispatcher) {
        val vm = FriendListViewModel(GetFriendsUseCase(FakeSocialRepository(AppResult.Success(listOf(maya, sena, jonas)))))
        assertTrue(vm.uiState.value.isFirstLoad)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(listOf("maya", "jonas"), state.readingNow.map { it.id })
        assertEquals(listOf("sena"), state.quietLately.map { it.id })
        assertEquals(Instant.parse("2026-12-01T09:15:30Z").toEpochMilliseconds(), state.readingNow[0].lastReadAtMillis)
        assertNull(state.readingNow[1].lastReadAtMillis)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `search narrows the loaded list without asking the server again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena, jonas)))
        val vm = FriendListViewModel(GetFriendsUseCase(social))
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.QueryChanged("  sEnA "))

        assertEquals(emptyList(), vm.uiState.value.readingNow)
        assertEquals(listOf("sena"), vm.uiState.value.quietLately.map { it.id })
        assertEquals(1, social.friendLoads)
    }

    @Test
    fun `a failed load shows the error, and retry loads again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Error(AppError.Timeout))
        val vm = FriendListViewModel(GetFriendsUseCase(social))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showsError)
        // An error is not an empty roster: NoFriends must not be shown for a server that is asleep.
        assertFalse(vm.uiState.value.isEmpty)

        social.friends = AppResult.Success(listOf(sena))
        vm.onEvent(FriendListEvent.RetryClicked)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showsError)
        assertEquals(listOf("sena"), vm.uiState.value.quietLately.map { it.id })
        assertEquals(2, social.friendLoads)
    }

    @Test
    fun `no friends at all is the cue for the empty screen`() = runTest(dispatcher) {
        val vm = FriendListViewModel(GetFriendsUseCase(FakeSocialRepository(AppResult.Success(emptyList()))))
        assertFalse(vm.uiState.value.isEmpty)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmpty)
    }
}
