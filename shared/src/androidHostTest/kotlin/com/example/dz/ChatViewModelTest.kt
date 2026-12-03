package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.Message
import com.example.dz.domain.repository.ChatRepository
import com.example.dz.domain.usecase.chat.GetMessagesUseCase
import com.example.dz.domain.usecase.chat.SendMessageUseCase
import com.example.dz.domain.usecase.social.GetFriendDetailsUseCase
import com.example.dz.presentation.social.chat.ChatEffect
import com.example.dz.presentation.social.chat.ChatEvent
import com.example.dz.presentation.social.chat.ChatViewModel
import com.example.dz.presentation.social.chat.SendStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val tappedAt = 1_800_000_000_000L
    private val yesterday = Instant.parse("2026-11-30T21:04:52Z")
    private val fromMaya = Message("m-1", "maya", "me", "Finished The Bear.", yesterday)

    /** A thread the test controls: what loading answers, and what each send answers. */
    private class Thread(var messages: AppResult<List<Message>>) : ChatRepository {
        val sent = mutableListOf<String>()
        var sendAnswer: (String) -> AppResult<Message> = { text ->
            AppResult.Success(Message("stored-$text", "me", "maya", text, Instant.parse("2026-12-01T09:30:00Z"), isMine = true))
        }
        var sendGate: CompletableDeferred<Unit>? = null
        var fetches = 0

        override suspend fun getChats() = AppResult.Success(emptyList<com.example.dz.domain.model.ChatSummary>())

        /** What the device kept from last time; null is nothing kept. */
        var cached: List<Message>? = null
        /** When set, fetching the thread waits on it — a server still waking up. */
        var fetchGate: CompletableDeferred<Unit>? = null

        override suspend fun getMessages(friendId: String): AppResult<List<Message>> {
            fetches++
            fetchGate?.await()
            return messages
        }

        override suspend fun getCachedMessages(friendId: String): List<Message>? = cached
        override suspend fun sendMessage(friendId: String, text: String): AppResult<Message> {
            sent += text
            sendGate?.await()
            return sendAnswer(text)
        }
    }

    private val maya = Friend("maya", "Maya Okonjo", currentBook = Book("b1", "Snow Country"))

    private fun viewModel(thread: Thread) = ChatViewModel(
        friendId = "maya",
        getMessages = GetMessagesUseCase(thread),
        sendMessage = SendMessageUseCase(thread),
        getFriendDetails = GetFriendDetailsUseCase(FakeSocialRepository(AppResult.Success(listOf(maya)))),
        now = { tappedAt },
    )

    @Test
    fun `the thread and who it is with load together, with each message's real time`() = runTest(dispatcher) {
        val vm = viewModel(Thread(AppResult.Success(listOf(fromMaya))))
        assertTrue(vm.uiState.value.isFirstLoad)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Maya Okonjo", state.friendName)
        assertEquals("Snow Country", state.friendCurrentBookTitle)
        assertEquals(yesterday.toEpochMilliseconds(), state.messages.single().sentAtMillis)
        assertFalse(state.messages.single().fromMe)
    }

    @Test
    fun `a thread that fails to load says so, and retry loads it`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Error(AppError.Timeout))
        val vm = viewModel(thread)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showsError)

        thread.messages = AppResult.Success(listOf(fromMaya))
        vm.onEvent(ChatEvent.RetryLoadClicked)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showsError)
        assertEquals(listOf("m-1"), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `a sent message shows at once as sending, then becomes the server's copy`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya))).apply { sendGate = CompletableDeferred() }
        val vm = viewModel(thread)
        advanceUntilIdle()

        vm.onEvent(ChatEvent.ComposerChanged("  Take the minute.  "))
        vm.onEvent(ChatEvent.SendClicked)
        advanceUntilIdle()

        val pending = vm.uiState.value.messages.last()
        assertEquals(SendStatus.Sending, pending.status)
        assertEquals("Take the minute.", pending.text)
        assertEquals(tappedAt, pending.sentAtMillis)
        assertEquals("", vm.uiState.value.composerText)

        thread.sendGate!!.complete(Unit)
        advanceUntilIdle()

        val stored = vm.uiState.value.messages.last()
        assertEquals("stored-Take the minute.", stored.id)
        assertEquals(SendStatus.Sent, stored.status)
        assertTrue(stored.fromMe)
        assertEquals(2, vm.uiState.value.messages.size)
    }

    @Test
    fun `a send that fails stays in the thread as not sent, and retrying it sends the same text`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya))).apply { sendAnswer = { AppResult.Error(AppError.Network) } }
        val vm = viewModel(thread)
        advanceUntilIdle()

        vm.onEvent(ChatEvent.ComposerChanged("Take the minute."))
        vm.onEvent(ChatEvent.SendClicked)
        advanceUntilIdle()

        val failed = vm.uiState.value.messages.last()
        assertEquals(SendStatus.Failed, failed.status)
        assertEquals("Take the minute.", failed.text)

        thread.sendAnswer = { text -> AppResult.Success(Message("m-9", "me", "maya", text, Instant.parse("2026-12-01T09:31:00Z"), isMine = true)) }
        vm.onEvent(ChatEvent.RetrySendClicked(failed.id))
        advanceUntilIdle()

        assertEquals(listOf("Take the minute.", "Take the minute."), thread.sent)
        assertEquals(listOf("m-1", "m-9"), vm.uiState.value.messages.map { it.id })
        assertEquals(SendStatus.Sent, vm.uiState.value.messages.last().status)
    }

    @Test
    fun `a reload keeps a message that has not been stored`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya))).apply { sendAnswer = { AppResult.Error(AppError.Network) } }
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ComposerChanged("Still here?"))
        vm.onEvent(ChatEvent.SendClicked)
        advanceUntilIdle()

        vm.onEvent(ChatEvent.RetryLoadClicked)
        advanceUntilIdle()

        assertEquals(listOf("Finished The Bear.", "Still here?"), vm.uiState.value.messages.map { it.text })
        assertEquals(SendStatus.Failed, vm.uiState.value.messages.last().status)
    }

    @Test
    fun `blank text and text past the server's limit are not sent`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(emptyList()))
        val vm = viewModel(thread)
        advanceUntilIdle()

        vm.onEvent(ChatEvent.ComposerChanged("   "))
        vm.onEvent(ChatEvent.SendClicked)
        vm.onEvent(ChatEvent.ComposerChanged("x".repeat(Message.MAX_TEXT_LENGTH + 1)))
        assertFalse(vm.uiState.value.canSend)
        vm.onEvent(ChatEvent.SendClicked)
        advanceUntilIdle()

        assertEquals(emptyList(), thread.sent)
        assertEquals(emptyList(), vm.uiState.value.messages)
    }

    @Test
    fun `the header opens the profile of whoever the thread is with`() = runTest(dispatcher) {
        val vm = viewModel(Thread(AppResult.Success(emptyList())))
        advanceUntilIdle()

        vm.onEvent(ChatEvent.FriendClicked)

        assertEquals(ChatEffect.NavigateToFriendDetail("maya"), vm.effects.first())
    }

    @Test
    fun `the header opens the profile even when who it is with failed to load`() = runTest(dispatcher) {
        // The id comes from the route, not the load: a thread whose header is still blank still
        // knows whose it is.
        val vm = ChatViewModel(
            friendId = "maya",
            getMessages = GetMessagesUseCase(Thread(AppResult.Success(emptyList()))),
            sendMessage = SendMessageUseCase(Thread(AppResult.Success(emptyList()))),
            getFriendDetails = GetFriendDetailsUseCase(FakeSocialRepository(AppResult.Error(AppError.Timeout))),
            now = { tappedAt },
        )
        advanceUntilIdle()
        assertEquals("", vm.uiState.value.friendName)

        vm.onEvent(ChatEvent.FriendClicked)

        assertEquals(ChatEffect.NavigateToFriendDetail("maya"), vm.effects.first())
    }

    // ── Checking for replies while the thread is open ─────────────────────────────────────────

    private val replyFromMaya = Message("m-2", "maya", "me", "Which chapter?", Instant.parse("2026-12-01T09:40:00Z"))

    private fun TestScope.wait(duration: Duration) {
        advanceTimeBy(duration.inWholeMilliseconds)
        runCurrent()
    }

    @Test
    fun `a reply that arrives while the thread is open shows without leaving it`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya)))
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ScreenResumed)

        thread.messages = AppResult.Success(listOf(fromMaya, replyFromMaya))
        wait(ChatViewModel.POLL_INTERVAL)

        assertEquals(listOf("m-1", "m-2"), vm.uiState.value.messages.map { it.id })
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `checking runs every five seconds while open, and stops when the screen is not`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya)))
        val vm = viewModel(thread)
        advanceUntilIdle()
        assertEquals(1, thread.fetches)

        vm.onEvent(ChatEvent.ScreenResumed)
        // The opening load has just answered: the first check waits a full interval, not zero.
        runCurrent()
        assertEquals(1, thread.fetches)
        wait(ChatViewModel.POLL_INTERVAL)
        wait(ChatViewModel.POLL_INTERVAL)
        assertEquals(3, thread.fetches)

        vm.onEvent(ChatEvent.ScreenPaused)
        wait(60.seconds)
        assertEquals(3, thread.fetches)

        // Back in front after being away: it catches up at once, then on the interval again.
        vm.onEvent(ChatEvent.ScreenResumed)
        runCurrent()
        assertEquals(4, thread.fetches)
        wait(ChatViewModel.POLL_INTERVAL)
        assertEquals(5, thread.fetches)
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a resume while already checking does not start a second check`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya)))
        val vm = viewModel(thread)
        advanceUntilIdle()

        vm.onEvent(ChatEvent.ScreenResumed)
        vm.onEvent(ChatEvent.ScreenResumed)
        wait(ChatViewModel.POLL_INTERVAL)

        assertEquals(2, thread.fetches)
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a server that does not answer is asked less and less often, and normally once it does`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya)))
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ScreenResumed)
        thread.messages = AppResult.Error(AppError.Network)

        // 5 s, then each failure doubles the wait: 10, 20, 40, and never past a minute.
        for ((gap, fetchesAfter) in listOf(5 to 2, 10 to 3, 20 to 4, 40 to 5, 60 to 6, 60 to 7)) {
            wait((gap - 1).seconds)
            assertEquals(fetchesAfter - 1, thread.fetches, "not yet, ${gap - 1} s into a $gap s wait")
            wait(1.seconds)
            assertEquals(fetchesAfter, thread.fetches, "after a $gap s wait")
        }

        thread.messages = AppResult.Success(listOf(fromMaya, replyFromMaya))
        wait(60.seconds)
        assertEquals(8, thread.fetches)
        wait(ChatViewModel.POLL_INTERVAL)
        assertEquals(9, thread.fetches)
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a failed check leaves the thread as it was and shows no error`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya)))
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ScreenResumed)

        thread.messages = AppResult.Error(AppError.Timeout)
        wait(ChatViewModel.POLL_INTERVAL)

        assertEquals(listOf("m-1"), vm.uiState.value.messages.map { it.id })
        assertEquals(null, vm.uiState.value.errorMessage)
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a check while a send is out does not show that message twice`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya))).apply { sendGate = CompletableDeferred() }
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ScreenResumed)

        vm.onEvent(ChatEvent.ComposerChanged("Chapter two."))
        vm.onEvent(ChatEvent.SendClicked)
        runCurrent()
        // The server has stored it, but its answer to the send is still on the way. The check
        // sees it — and a reply after it.
        val stored = Message("stored-Chapter two.", "me", "maya", "Chapter two.", Instant.parse("2026-12-01T09:30:00Z"), isMine = true)
        thread.messages = AppResult.Success(listOf(fromMaya, stored, replyFromMaya))
        wait(ChatViewModel.POLL_INTERVAL)

        assertEquals(
            listOf("Finished The Bear." to SendStatus.Sent, "Which chapter?" to SendStatus.Sent, "Chapter two." to SendStatus.Sending),
            vm.uiState.value.messages.map { it.text to it.status },
        )

        thread.sendGate!!.complete(Unit)
        runCurrent()
        wait(ChatViewModel.POLL_INTERVAL)

        val messages = vm.uiState.value.messages
        assertEquals(1, messages.count { it.text == "Chapter two." })
        assertEquals(listOf("m-1", "m-2", "stored-Chapter two."), messages.map { it.id })
        assertTrue(messages.all { it.status == SendStatus.Sent })
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a message that failed to send survives every check, last, ready to retry`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya))).apply { sendAnswer = { AppResult.Error(AppError.Network) } }
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ComposerChanged("Still here?"))
        vm.onEvent(ChatEvent.SendClicked)
        advanceUntilIdle()
        val failedId = vm.uiState.value.messages.last().id

        vm.onEvent(ChatEvent.ScreenResumed)
        thread.messages = AppResult.Success(listOf(fromMaya, replyFromMaya))
        wait(ChatViewModel.POLL_INTERVAL)
        wait(ChatViewModel.POLL_INTERVAL)

        val messages = vm.uiState.value.messages
        assertEquals(listOf("m-1", "m-2", failedId), messages.map { it.id })
        assertEquals(SendStatus.Failed, messages.last().status)
        assertEquals("Still here?", messages.last().text)
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a check only ever adds after what is shown, and leaves an unchanged thread alone`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya, replyFromMaya)))
        val vm = viewModel(thread)
        advanceUntilIdle()
        vm.onEvent(ChatEvent.ScreenResumed)
        val before = vm.uiState.value.messages

        wait(ChatViewModel.POLL_INTERVAL)
        // Nothing new: the very same list, so nothing on screen redraws or shifts.
        assertTrue(before === vm.uiState.value.messages)

        // The answer repeats ids and comes back in another order: what is shown keeps its place,
        // and only the one new message is added, after it.
        val later = Message("m-3", "maya", "me", "Mine too.", Instant.parse("2026-12-01T09:41:00Z"))
        thread.messages = AppResult.Success(listOf(replyFromMaya, fromMaya, later, later))
        wait(ChatViewModel.POLL_INTERVAL)

        assertEquals(listOf("m-1", "m-2", "m-3"), vm.uiState.value.messages.map { it.id })
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    @Test
    fun `a thread that failed to open fills in when a later check gets through`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Error(AppError.Timeout))
        val vm = viewModel(thread)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showsError)
        vm.onEvent(ChatEvent.ScreenResumed)

        thread.messages = AppResult.Success(listOf(fromMaya))
        wait(ChatViewModel.POLL_INTERVAL)

        assertFalse(vm.uiState.value.showsError)
        assertEquals(listOf("m-1"), vm.uiState.value.messages.map { it.id })
        vm.onEvent(ChatEvent.ScreenPaused)
    }

    // ── Opening on what was there last time ──────────────────────────────────────────────────

    @Test
    fun `a thread opens on what was there last time, and the server's whole thread replaces it`() = runTest(dispatcher) {
        val older = Message("m-0", "me", "maya", "Started The Bear.", Instant.parse("2026-11-29T10:00:00Z"), isMine = true)
        val thread = Thread(AppResult.Success(listOf(older, fromMaya, replyFromMaya))).apply {
            // Only the newest is kept, and it is behind the server.
            cached = listOf(fromMaya)
            fetchGate = CompletableDeferred()
        }
        // Asking for Maya herself fails: her name can only come from the friends kept.
        val social = FakeSocialRepository(AppResult.Error(AppError.Timeout)).apply { cachedFriends = listOf(maya) }
        val vm = ChatViewModel("maya", GetMessagesUseCase(thread), SendMessageUseCase(thread), GetFriendDetailsUseCase(social), now = { tappedAt })
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isFirstLoad, "no spinner: there is something to show")
        assertEquals(listOf("m-1"), vm.uiState.value.messages.map { it.id })
        assertEquals("Maya Okonjo", vm.uiState.value.friendName, "who it is with, from the friends kept")

        thread.fetchGate!!.complete(Unit)
        advanceUntilIdle()

        // Older messages the cache did not hold come in above it, in the server's order.
        assertEquals(listOf("m-0", "m-1", "m-2"), vm.uiState.value.messages.map { it.id })
        assertEquals("Maya Okonjo", vm.uiState.value.friendName, "a failed lookup does not blank what was known")
    }

    @Test
    fun `offline, the thread kept from last time stays, with no error card over it`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Error(AppError.Network)).apply { cached = listOf(fromMaya) }
        val vm = viewModel(thread)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showsError)
        assertEquals(listOf("m-1"), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `a message sent before the server answers is still there, last, when it does`() = runTest(dispatcher) {
        val thread = Thread(AppResult.Success(listOf(fromMaya, replyFromMaya))).apply {
            cached = listOf(fromMaya)
            fetchGate = CompletableDeferred()
            sendAnswer = { AppResult.Error(AppError.Network) }
        }
        val vm = viewModel(thread)
        runCurrent()
        vm.onEvent(ChatEvent.ComposerChanged("Hello?"))
        vm.onEvent(ChatEvent.SendClicked)
        runCurrent()

        thread.fetchGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("Finished The Bear.", "Which chapter?", "Hello?"), vm.uiState.value.messages.map { it.text })
        assertEquals(SendStatus.Failed, vm.uiState.value.messages.last().status)
    }
}
