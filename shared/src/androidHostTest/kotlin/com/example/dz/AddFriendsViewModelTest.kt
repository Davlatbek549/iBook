package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.SocialUser
import com.example.dz.domain.usecase.social.GetSuggestedReadersUseCase
import com.example.dz.domain.usecase.social.SendFriendRequestUseCase
import com.example.dz.presentation.social.invite_friends.AddStatus
import com.example.dz.presentation.social.invite_friends.InviteFriendsEvent
import com.example.dz.presentation.social.invite_friends.InviteFriendsViewModel
import com.example.dz.presentation.social.no_friends.NoFriendsEffect
import com.example.dz.presentation.social.no_friends.NoFriendsEvent
import com.example.dz.presentation.social.no_friends.NoFriendsViewModel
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Invite's "Already on dz" and the teaser on No friends yet, both from `/friends/suggested`. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddFriendsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val rosa = SocialUser("rosa", "Rosa Iqbal")
    private val tomas = SocialUser("tomas", "Tomas Élan", "https://cdn/tomas.jpg")
    private val sena = SocialUser("sena", "Sena Aydin")
    private val dev = SocialUser("dev", "Dev Raman")

    private fun invite(social: FakeSocialRepository) =
        InviteFriendsViewModel(GetSuggestedReadersUseCase(social), SendFriendRequestUseCase(social))

    @Test
    fun `already on dz is the server's suggestions, and nothing made up`() = runTest(dispatcher) {
        val vm = invite(FakeSocialRepository(suggested = AppResult.Success(listOf(rosa, tomas))))
        assertTrue(vm.uiState.value.isFirstLoad)
        advanceUntilIdle()

        assertEquals(listOf("Rosa Iqbal", "Tomas Élan"), vm.uiState.value.suggestions.map { it.name })
        assertEquals("https://cdn/tomas.jpg", vm.uiState.value.suggestions[1].avatarUrl)
        assertTrue(vm.uiState.value.suggestions.all { it.status == AddStatus.Idle })
    }

    @Test
    fun `nobody to suggest is said plainly, and a failed load can be retried`() = runTest(dispatcher) {
        val social = FakeSocialRepository(suggested = AppResult.Error(AppError.Timeout))
        val vm = invite(social)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showsError)

        social.suggested = AppResult.Success(emptyList())
        vm.onEvent(InviteFriendsEvent.RetryClicked)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasNoSuggestions)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `add sends a real request once and the row says requested`() = runTest(dispatcher) {
        val social = FakeSocialRepository(suggested = AppResult.Success(listOf(rosa, tomas)))
        val vm = invite(social)
        advanceUntilIdle()

        vm.onEvent(InviteFriendsEvent.AddClicked("rosa"))
        assertEquals(AddStatus.Sending, vm.uiState.value.suggestions[0].status)
        vm.onEvent(InviteFriendsEvent.AddClicked("rosa"))
        advanceUntilIdle()

        assertEquals(listOf("rosa"), social.requestsSent)
        assertEquals(AddStatus.Requested, vm.uiState.value.suggestions[0].status)
        assertEquals(AddStatus.Idle, vm.uiState.value.suggestions[1].status)
    }

    @Test
    fun `already pending reads as requested and already friends as friends, not as failures`() = runTest(dispatcher) {
        val social = FakeSocialRepository(suggested = AppResult.Success(listOf(rosa, tomas)))
        val vm = invite(social)
        advanceUntilIdle()

        social.sendAnswer = AppResult.Error(AppError.FriendRequest(AppError.FriendRequestReason.AlreadyPending))
        vm.onEvent(InviteFriendsEvent.AddClicked("rosa"))
        advanceUntilIdle()
        social.sendAnswer = AppResult.Error(AppError.FriendRequest(AppError.FriendRequestReason.AlreadyFriends))
        vm.onEvent(InviteFriendsEvent.AddClicked("tomas"))
        advanceUntilIdle()

        assertEquals(listOf(AddStatus.Requested, AddStatus.Friends), vm.uiState.value.suggestions.map { it.status })
    }

    @Test
    fun `a request that fails says so on the row and can be sent again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(suggested = AppResult.Success(listOf(rosa)))
        val vm = invite(social)
        advanceUntilIdle()

        social.sendAnswer = AppResult.Error(AppError.Network)
        vm.onEvent(InviteFriendsEvent.AddClicked("rosa"))
        advanceUntilIdle()
        assertEquals(AddStatus.Failed, vm.uiState.value.suggestions.single().status)

        social.sendAnswer = AppResult.Success(Unit)
        vm.onEvent(InviteFriendsEvent.AddClicked("rosa"))
        advanceUntilIdle()

        assertEquals(listOf("rosa", "rosa"), social.requestsSent)
        assertEquals(AddStatus.Requested, vm.uiState.value.suggestions.single().status)
    }

    @Test
    fun `no friends yet shows at most three real readers, and none when there are none`() = runTest(dispatcher) {
        val four = NoFriendsViewModel(GetSuggestedReadersUseCase(FakeSocialRepository(suggested = AppResult.Success(listOf(rosa, tomas, sena, dev)))))
        val failed = NoFriendsViewModel(GetSuggestedReadersUseCase(FakeSocialRepository(suggested = AppResult.Error(AppError.Network))))
        advanceUntilIdle()

        assertEquals(listOf("rosa", "tomas", "sena"), four.uiState.value.teaser.map { it.id })
        assertEquals(emptyList(), failed.uiState.value.teaser)
    }

    @Test
    fun `find friends goes to the readers to add, not back to an empty list`() = runTest(dispatcher) {
        val vm = NoFriendsViewModel(GetSuggestedReadersUseCase(FakeSocialRepository()))
        vm.onEvent(NoFriendsEvent.FindFriendsClicked)
        assertEquals(NoFriendsEffect.NavigateToInvite, vm.effects.first())
    }
}
