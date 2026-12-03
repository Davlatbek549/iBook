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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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

        override suspend fun getMessages(friendId: String) = messages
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
}
