package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser
import com.example.dz.domain.usecase.chat.GetChatsUseCase
import com.example.dz.domain.usecase.social.AcceptFriendRequestUseCase
import com.example.dz.domain.usecase.social.DeclineFriendRequestUseCase
import com.example.dz.domain.usecase.social.GetFriendRequestsUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.domain.usecase.social.RemoveFriendUseCase
import com.example.dz.domain.usecase.social.SetFriendPreferencesUseCase
import com.example.dz.presentation.social.friends.FriendAction
import com.example.dz.presentation.social.friends.FriendListEffect
import com.example.dz.presentation.social.friends.FriendListEvent
import com.example.dz.presentation.social.friends.FriendListViewModel
import kotlinx.coroutines.CompletableDeferred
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

    private val fromRosa = FriendRequest("r1", SocialUser("rosa", "Rosa Iqbal"), Instant.parse("2026-12-01T08:00:00Z"))
    private val fromTomas = FriendRequest("r2", SocialUser("tomas", "Tomas Élan"), Instant.parse("2026-11-30T08:00:00Z"))

    private fun viewModel(social: FakeSocialRepository, chats: FakeChatRepository = FakeChatRepository()) = FriendListViewModel(
        GetFriendsUseCase(social),
        GetFriendRequestsUseCase(social),
        AcceptFriendRequestUseCase(social),
        DeclineFriendRequestUseCase(social),
        GetChatsUseCase(chats),
        SetFriendPreferencesUseCase(social),
        RemoveFriendUseCase(social),
    )

    @Test
    fun `friends split on whether the server sent a current book`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya, sena, jonas))))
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
    fun `tapping a row opens the chat, and tapping its avatar opens the profile`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya))))
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.FriendClicked("maya"))
        assertEquals(FriendListEffect.NavigateToChat("maya"), vm.effects.first())

        vm.onEvent(FriendListEvent.FriendAvatarClicked("maya"))
        assertEquals(FriendListEffect.NavigateToFriendDetail("maya"), vm.effects.first())
    }

    @Test
    fun `search narrows the loaded list without asking the server again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena, jonas)))
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.QueryChanged("  sEnA "))

        assertEquals(emptyList(), vm.uiState.value.readingNow)
        assertEquals(listOf("sena"), vm.uiState.value.quietLately.map { it.id })
        assertEquals(1, social.friendLoads)
    }

    @Test
    fun `a failed load shows the error, and retry loads again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Error(AppError.Timeout))
        val vm = viewModel(social)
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
        val vm = viewModel(FakeSocialRepository(AppResult.Success(emptyList())))
        assertFalse(vm.uiState.value.isEmpty)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmpty)
    }

    @Test
    fun `waiting requests fill the banner, and keep an account with no friends off the empty screen`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(emptyList()), AppResult.Success(listOf(fromRosa, fromTomas))))
        advanceUntilIdle()

        assertEquals(listOf("Rosa Iqbal", "Tomas Élan"), vm.uiState.value.requests.map { it.fromName })
        assertEquals(fromRosa.sentAt.toEpochMilliseconds(), vm.uiState.value.requests[0].sentAtMillis)
        assertFalse(vm.uiState.value.isEmpty)
    }

    @Test
    fun `accepting reloads both the list and the banner from the server`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(sena)), AppResult.Success(listOf(fromRosa, fromTomas)))
        val vm = viewModel(social)
        advanceUntilIdle()
        vm.onEvent(FriendListEvent.ReviewRequestsClicked)

        vm.onEvent(FriendListEvent.AcceptRequestClicked("r1"))
        assertEquals(setOf("r1"), vm.uiState.value.answeringRequestIds)
        // A second tap while the first is on its way is not a second request.
        vm.onEvent(FriendListEvent.AcceptRequestClicked("r1"))
        advanceUntilIdle()

        assertEquals(listOf("accept:r1"), social.answered)
        assertEquals(2, social.friendLoads)
        assertEquals(2, social.requestLoads)
        assertEquals(listOf("sena", "rosa"), vm.uiState.value.quietLately.map { it.id })
        assertEquals(listOf("r2"), vm.uiState.value.requests.map { it.id })
        assertTrue(vm.uiState.value.isReviewingRequests)
        assertEquals(emptySet(), vm.uiState.value.answeringRequestIds)
    }

    @Test
    fun `declining the last request reloads and closes the sheet`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(sena)), AppResult.Success(listOf(fromRosa)))
        val vm = viewModel(social)
        advanceUntilIdle()
        vm.onEvent(FriendListEvent.ReviewRequestsClicked)

        vm.onEvent(FriendListEvent.DeclineRequestClicked("r1"))
        advanceUntilIdle()

        assertEquals(listOf("decline:r1"), social.answered)
        assertEquals(listOf("sena"), vm.uiState.value.quietLately.map { it.id })
        assertEquals(emptyList(), vm.uiState.value.requests)
        assertFalse(vm.uiState.value.isReviewingRequests)
    }

    @Test
    fun `a failed answer says why in the sheet and leaves the request to try again`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(sena)), AppResult.Success(listOf(fromRosa)))
        val vm = viewModel(social)
        advanceUntilIdle()
        vm.onEvent(FriendListEvent.ReviewRequestsClicked)

        social.answer = AppResult.Error(AppError.Network)
        vm.onEvent(FriendListEvent.AcceptRequestClicked("r1"))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.requestError!!.contains("connection"))
        assertEquals(listOf("r1"), vm.uiState.value.requests.map { it.id })
        assertTrue(vm.uiState.value.isReviewingRequests)
        assertEquals(emptySet(), vm.uiState.value.answeringRequestIds)
    }

    @Test
    fun `a request answered elsewhere is explained rather than called a connection problem`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(sena)), AppResult.Success(listOf(fromRosa)))
        val vm = viewModel(social)
        advanceUntilIdle()

        social.answer = AppResult.Error(AppError.NotFound)
        vm.onEvent(FriendListEvent.DeclineRequestClicked("r1"))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.requestError!!.contains("no longer waiting"))
        assertEquals(2, social.requestLoads)
    }

    @Test
    fun `requests that fail to load hide the banner but not the friends`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(sena)), AppResult.Error(AppError.Network)))
        advanceUntilIdle()

        assertEquals(emptyList(), vm.uiState.value.requests)
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(listOf("sena"), vm.uiState.value.quietLately.map { it.id })
    }

    @Test
    fun `with no friends, requests that fail to load are the screen's error, not an empty roster`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(emptyList()), AppResult.Error(AppError.Timeout)))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showsError)
        assertFalse(vm.uiState.value.isEmpty)
    }

    // ── Unread badges ─────────────────────────────────────────────────────────────────────────

    @Test
    fun `each friend's row carries how many of their messages are unopened`() = runTest(dispatcher) {
        val chats = FakeChatRepository(AppResult.Success(listOf(unread("maya", 3), unread("sena", 0))))
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya, sena, jonas))), chats)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(3, state.unreadFor("maya"))
        assertEquals(0, state.unreadFor("sena"))
        assertEquals(0, state.unreadFor("jonas"))
    }

    @Test
    fun `counts that fail to load cost only the badges, never the list`() = runTest(dispatcher) {
        val chats = FakeChatRepository(AppResult.Error(AppError.Timeout))
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya, sena))), chats)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNull(state.errorMessage)
        assertEquals(listOf("maya"), state.readingNow.map { it.id })
        assertEquals(0, state.unreadFor("maya"))
    }

    @Test
    fun `coming back to the screen asks for the counts again, and only the counts`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena)))
        val chats = FakeChatRepository(AppResult.Success(listOf(unread("maya", 2))))
        val vm = viewModel(social, chats)
        advanceUntilIdle()

        // The first resume arrives with the opening load, which already asked.
        vm.onEvent(FriendListEvent.ScreenResumed)
        advanceUntilIdle()
        assertEquals(1, chats.chatLoads)

        // Back from Maya's thread: opening it marked her messages read on the server.
        chats.chats = AppResult.Success(emptyList())
        vm.onEvent(FriendListEvent.ScreenResumed)
        advanceUntilIdle()

        assertEquals(2, chats.chatLoads)
        assertEquals(1, social.friendLoads)
        assertEquals(0, vm.uiState.value.unreadFor("maya"))
    }

    @Test
    fun `a refresh that fails keeps the counts already shown`() = runTest(dispatcher) {
        val chats = FakeChatRepository(AppResult.Success(listOf(unread("maya", 2))))
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya))), chats)
        advanceUntilIdle()
        vm.onEvent(FriendListEvent.ScreenResumed)

        chats.chats = AppResult.Error(AppError.Network)
        vm.onEvent(FriendListEvent.ScreenResumed)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.unreadFor("maya"))
    }

    // ── Opening on what was there last time ──────────────────────────────────────────────────

    @Test
    fun `the list opens on what was there last time while the server wakes, then shows its answer`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, jonas)), AppResult.Success(emptyList())).apply {
            cachedFriends = listOf(maya)
            cachedRequests = listOf(fromRosa)
            friendsGate = kotlinx.coroutines.CompletableDeferred()
        }
        val chats = FakeChatRepository(AppResult.Success(emptyList())).apply { cachedChats = listOf(unread("maya", 1)) }
        val vm = viewModel(social, chats)
        advanceUntilIdle()

        var state = vm.uiState.value
        assertFalse(state.isFirstLoad, "no spinner: there is something to show")
        assertEquals(listOf("maya"), state.readingNow.map { it.id })
        assertEquals(listOf("Rosa Iqbal"), state.requests.map { it.fromName })
        assertEquals(1, state.unreadFor("maya"))
        assertFalse(state.isEmpty)

        social.friendsGate!!.complete(Unit)
        advanceUntilIdle()

        state = vm.uiState.value
        assertEquals(listOf("maya", "jonas"), state.readingNow.map { it.id })
        assertEquals(emptyList(), state.requests)
        assertEquals(0, state.unreadFor("maya"))
    }

    @Test
    fun `offline, the list keeps what was there last time, without an error over it`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Error(AppError.Network), AppResult.Error(AppError.Network)).apply {
            cachedFriends = listOf(maya, sena)
            cachedRequests = listOf(fromRosa)
        }
        val chats = FakeChatRepository(AppResult.Error(AppError.Network)).apply { cachedChats = listOf(unread("sena", 2)) }
        val vm = viewModel(social, chats)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.showsError)
        assertFalse(state.isEmpty, "an unreachable server is not an empty roster")
        assertEquals(listOf("maya"), state.readingNow.map { it.id })
        assertEquals(listOf("sena"), state.quietLately.map { it.id })
        assertEquals(listOf("Rosa Iqbal"), state.requests.map { it.fromName })
        assertEquals(2, state.unreadFor("sena"))
    }

    @Test
    fun `with nothing kept, an unreachable server is still the screen's error`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Error(AppError.Network)))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showsError)
    }

    // Swipe actions

    private fun FriendListViewModel.row(id: String) = uiState.value.friends.firstOrNull { it.id == id }

    @Test
    fun `muting shows at once, sends only muted, and stays after the server agrees`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena))).apply { preferencesGate = gate }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.MuteToggled("sena"))
        assertEquals(true, vm.row("sena")?.muted, "the marker shows before the server answers")
        advanceUntilIdle()
        assertEquals(listOf("sena muted=true"), social.preferencesSent)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(true, vm.row("sena")?.muted)
        assertNull(vm.uiState.value.failure)
    }

    @Test
    fun `archiving moves a friend into the Archived section, which starts closed`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya, sena))))
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.ArchiveToggled("maya"))
        val state = vm.uiState.value
        assertEquals(emptyList(), state.readingNow.map { it.id })
        assertEquals(listOf("maya"), state.archived.map { it.id })
        assertFalse(state.isArchivedExpanded)

        vm.onEvent(FriendListEvent.ArchivedSectionToggled)
        assertTrue(vm.uiState.value.isArchivedExpanded)
    }

    @Test
    fun `search reaches archived friends too`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(maya, sena.copy(archived = true)))))
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.QueryChanged("sen"))
        assertEquals(listOf("sena"), vm.uiState.value.archived.map { it.id })
        vm.onEvent(FriendListEvent.QueryChanged("maya"))
        assertEquals(emptyList(), vm.uiState.value.archived)
    }

    @Test
    fun `a failed mute is put back, with the failure for the toast`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(sena))).apply { preferencesError = AppError.Network }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.MuteToggled("sena"))
        advanceUntilIdle()

        assertEquals(false, vm.row("sena")?.muted)
        val failure = assertNotNull(vm.uiState.value.failure)
        assertEquals(FriendAction.Mute, failure.action)
        assertEquals("Sena Aydin", failure.friendName)

        vm.onEvent(FriendListEvent.FailureShown)
        assertNull(vm.uiState.value.failure)
    }

    @Test
    fun `a failed unarchive goes back to archived`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(sena.copy(archived = true)))).apply {
            preferencesError = AppError.Network
        }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.ArchiveToggled("sena"))
        assertEquals(false, vm.row("sena")?.archived)
        advanceUntilIdle()
        assertEquals(true, vm.row("sena")?.archived)
        assertEquals(FriendAction.Unarchive, vm.uiState.value.failure?.action)
    }

    @Test
    fun `a 404 on a mute means they are no longer friends, so the row goes without a toast`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena))).apply { preferencesError = AppError.NotFound }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.MuteToggled("sena"))
        advanceUntilIdle()
        assertNull(vm.row("sena"))
        assertNull(vm.uiState.value.failure)
    }

    @Test
    fun `mute then unmute before either answers ends where the reader left it`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository(AppResult.Success(listOf(sena))).apply { preferencesGate = gate }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.MuteToggled("sena"))
        vm.onEvent(FriendListEvent.MuteToggled("sena"))
        assertEquals(false, vm.row("sena")?.muted)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("sena muted=true", "sena muted=false"), social.preferencesSent)
        assertEquals(false, vm.row("sena")?.muted)
    }

    @Test
    fun `a reload while a mute is on its way keeps the row muted`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository(AppResult.Success(listOf(sena))).apply { preferencesGate = gate }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.MuteToggled("sena"))
        vm.onEvent(FriendListEvent.RetryClicked)
        advanceUntilIdle()
        assertEquals(true, vm.row("sena")?.muted, "the server's old answer doesn't undo the mute on screen")
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(true, vm.row("sena")?.muted)
    }

    @Test
    fun `delete only asks, and nothing is sent until the reader confirms`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena)))
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.DeleteClicked("sena"))
        assertEquals("sena", vm.uiState.value.confirmingRemoval?.id)
        vm.onEvent(FriendListEvent.RemoveDismissed)
        advanceUntilIdle()
        assertNull(vm.uiState.value.confirmingRemoval)
        assertEquals(emptyList(), social.removed)
        assertEquals("sena", vm.row("sena")?.id)

        vm.onEvent(FriendListEvent.DeleteClicked("sena"))
        vm.onEvent(FriendListEvent.RemoveConfirmed)
        assertNull(vm.row("sena"), "the row goes before the server answers")
        assertNull(vm.uiState.value.confirmingRemoval)
        advanceUntilIdle()
        assertEquals(listOf("sena"), social.removed)
        assertNull(vm.row("sena"))
    }

    @Test
    fun `a failed delete puts the friend back where they were`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena, jonas))).apply { removeError = AppError.Network }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.DeleteClicked("sena"))
        vm.onEvent(FriendListEvent.RemoveConfirmed)
        advanceUntilIdle()
        assertEquals(listOf("maya", "sena", "jonas"), vm.uiState.value.friends.map { it.id })
        assertEquals(FriendAction.Remove, vm.uiState.value.failure?.action)
    }

    @Test
    fun `a 404 on delete counts as done`() = runTest(dispatcher) {
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena))).apply { removeError = AppError.NotFound }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.DeleteClicked("sena"))
        vm.onEvent(FriendListEvent.RemoveConfirmed)
        advanceUntilIdle()
        assertNull(vm.row("sena"))
        assertNull(vm.uiState.value.failure)
    }

    @Test
    fun `a reload while a delete is on its way doesn't bring the friend back`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository(AppResult.Success(listOf(maya, sena))).apply { removeGate = gate }
        val vm = viewModel(social)
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.DeleteClicked("sena"))
        vm.onEvent(FriendListEvent.RemoveConfirmed)
        vm.onEvent(FriendListEvent.RetryClicked)
        advanceUntilIdle()
        assertNull(vm.row("sena"))
        gate.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.row("sena"))
    }

    @Test
    fun `removing the last friend hands off to the empty screen`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(sena))))
        advanceUntilIdle()

        vm.onEvent(FriendListEvent.DeleteClicked("sena"))
        vm.onEvent(FriendListEvent.RemoveConfirmed)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmpty)
    }

    @Test
    fun `muted and archived come through from the server`() = runTest(dispatcher) {
        val vm = viewModel(FakeSocialRepository(AppResult.Success(listOf(sena.copy(muted = true), maya.copy(archived = true)))))
        advanceUntilIdle()
        assertEquals(true, vm.row("sena")?.muted)
        assertEquals(listOf("maya"), vm.uiState.value.archived.map { it.id })
        assertEquals(listOf("sena"), vm.uiState.value.quietLately.map { it.id })
    }
}
