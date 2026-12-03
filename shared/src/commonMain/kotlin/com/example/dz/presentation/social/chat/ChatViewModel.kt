package com.example.dz.presentation.social.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.domain.usecase.chat.GetMessagesUseCase
import com.example.dz.domain.usecase.chat.SendMessageUseCase
import com.example.dz.domain.usecase.social.GetFriendDetailsUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ChatViewModel(
    private val friendId: String,
    private val getMessages: GetMessagesUseCase,
    private val sendMessage: SendMessageUseCase,
    private val getFriendDetails: GetFriendDetailsUseCase,
    /** The clock a message still on its way is stamped with. Tests pass a fixed one. */
    private val now: () -> Long = ::currentEpochMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        ChatUiState(friendId = friendId, isLoading = true)
    )
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ChatEffect>()
    val effects = _effects.asSharedFlow()

    /** Ids for messages not stored yet, unique for the life of this screen. */
    private var pendingCount = 0

    /** Sends that have not answered yet. While any is out, a fetch holds back the reader's own messages. */
    private var sendsInFlight = 0

    /** Checking the thread for replies, while the screen is in front. */
    private var pollJob: Job? = null

    /** The first resume follows the opening load; any later one has been away and catches up at once. */
    private var resumedBefore = false

    /** The cached thread is for opening on; once anything is on screen it has nothing to add. */
    private var triedCache = false

    init {
        load()
    }

    fun onEvent(event: ChatEvent) {
        when (event) {
            ChatEvent.BackClicked -> emitEffect(ChatEffect.NavigateBack)
            ChatEvent.FriendClicked -> emitEffect(ChatEffect.NavigateToFriendDetail(friendId))
            ChatEvent.SendClicked -> send()
            ChatEvent.RetryLoadClicked -> load()
            is ChatEvent.ComposerChanged -> _uiState.update { it.copy(composerText = event.text) }
            is ChatEvent.RetrySendClicked -> retry(event.messageId)
            ChatEvent.ScreenResumed -> startPolling()
            ChatEvent.ScreenPaused -> stopPolling()
        }
    }

    /**
     * Asks the server for the thread and who it is with. On opening, what was cached last time is
     * shown while it asks — a host waking from sleep can take a minute — and the server's thread
     * then takes its place. If the server cannot be reached, the cached thread stays, with no
     * error card over it, and the checks while the screen is open keep trying.
     */
    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            coroutineScope {
                val messagesAsync = async { getMessages(friendId) }
                val friendAsync = async { getFriendDetails(friendId) }
                if (!triedCache) {
                    triedCache = true
                    showCached()
                }

                val messagesResult = messagesAsync.await()
                val friend = (friendAsync.await() as? AppResult.Success)?.data

                _uiState.update {
                    val withFriend = it.copy(
                        friendName = friend?.name ?: it.friendName,
                        friendAvatarUrl = friend?.avatarUrl ?: it.friendAvatarUrl,
                        friendCurrentBookTitle = friend?.currentBook?.title ?: it.friendCurrentBookTitle,
                        isLoading = false,
                    )
                    when (messagesResult) {
                        is AppResult.Success -> withFriend.copy(
                            messages = replaceThread(
                                it.messages,
                                messagesResult.data.map { message -> message.toChatMessageUi() },
                                holdBackMine = sendsInFlight > 0,
                            ),
                            errorMessage = null
                        )
                        is AppResult.Error -> withFriend.copy(errorMessage = messagesResult.error.toPresentationMessage())
                    }
                }
            }
        }
    }

    private suspend fun showCached() {
        val messages = getMessages.cached(friendId)
        val friend = getFriendDetails.cached(friendId)
        if (messages == null && friend == null) return
        _uiState.update {
            it.copy(
                friendName = it.friendName.ifEmpty { friend?.name.orEmpty() },
                friendAvatarUrl = it.friendAvatarUrl ?: friend?.avatarUrl,
                friendCurrentBookTitle = it.friendCurrentBookTitle ?: friend?.currentBook?.title,
                // Only into an empty thread: the server's answer, or a message being sent, wins.
                messages = if (it.messages.isEmpty() && messages != null) messages.map { m -> m.toChatMessageUi() } else it.messages,
            )
        }
    }

    /**
     * The message goes on screen at once as Sending and is swapped for the server's copy once it
     * is stored. If it is not, it stays, marked Failed, for the reader to send again. It is never
     * quietly dropped, and its text is never lost with it.
     */
    private fun send() {
        val state = _uiState.value
        if (!state.canSend) return
        val pending = ChatMessageUi(
            id = "pending-${pendingCount++}",
            text = state.composerText.trim(),
            fromMe = true,
            sentAtMillis = now(),
            status = SendStatus.Sending,
        )
        _uiState.update { it.copy(messages = it.messages + pending, composerText = "") }
        deliver(pending)
    }

    private fun retry(messageId: String) {
        val failed = _uiState.value.messages
            .firstOrNull { it.id == messageId && it.status == SendStatus.Failed } ?: return
        val again = failed.copy(status = SendStatus.Sending, sentAtMillis = now())
        // Moved to the end: it is being sent now, after anything that arrived in the meantime.
        _uiState.update { it.copy(messages = it.messages.filterNot { message -> message.id == messageId } + again) }
        deliver(again)
    }

    private fun deliver(pending: ChatMessageUi) {
        sendsInFlight++
        viewModelScope.launch {
            val result = sendMessage(friendId, pending.text)
            _uiState.update { state ->
                val stored = (result as? AppResult.Success)?.data?.toChatMessageUi()
                // A fetch can only have shown it already if it was not held back, but the id is
                // what decides: one message on screen once, whichever way it arrived.
                val alreadyShown = stored != null && state.messages.any { it.id == stored.id }
                state.copy(
                    messages = state.messages.mapNotNull { message ->
                        when {
                            message.id != pending.id -> message
                            alreadyShown -> null
                            stored != null -> stored
                            else -> message.copy(status = SendStatus.Failed)
                        }
                    }
                )
            }
            sendsInFlight--
        }
    }

    private fun merged(onScreen: List<ChatMessageUi>, stored: List<ChatMessageUi>): List<ChatMessageUi> =
        mergeThread(onScreen, stored, holdBackMine = sendsInFlight > 0)

    /**
     * A reply only reaches the screen if the screen asks, so while it is in front it asks every
     * [POLL_INTERVAL]. One request at a time: the next wait starts when the last answer is in, so
     * a slow server never has more than one of these waiting on it.
     */
    private fun startPolling() {
        if (pollJob?.isActive == true) return
        val catchUp = resumedBefore
        resumedBefore = true
        pollJob = viewModelScope.launch {
            var wait = if (catchUp) Duration.ZERO else POLL_INTERVAL
            while (true) {
                delay(wait)
                wait = if (poll()) POLL_INTERVAL else nextBackoff(wait)
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    /**
     * One quiet check: no spinner, no error card. A failure only stretches the wait before the
     * next one; the thread on screen stays as it was. Returns whether the server answered.
     */
    private suspend fun poll(): Boolean {
        // The opening load or a retry is already asking; its answer is this one.
        if (_uiState.value.isLoading) return true
        return when (val result = getMessages(friendId)) {
            is AppResult.Success -> {
                val stored = result.data.map { it.toChatMessageUi() }
                _uiState.update { it.copy(messages = merged(it.messages, stored), errorMessage = null) }
                true
            }
            is AppResult.Error -> false
        }
    }

    private fun emitEffect(effect: ChatEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }

    internal companion object {
        /**
         * Five seconds. Fetching a thread is not a plain read on dz-server: it marks the friend's
         * messages read first, so every check is a write transaction (a friendship lookup, an
         * update, the thread query). At one second an open chat would be sixty of those a
         * minute; at five it is twelve. A reply waits at most five seconds to appear, two and a
         * half on average, which is short next to the time the friend took to type it.
         */
        val POLL_INTERVAL: Duration = 5.seconds

        /**
         * A failed check waits twice as long as the last before trying again — 10, 20, 40 —
         * up to a minute, and the first answer goes back to [POLL_INTERVAL]. A host that has
         * gone to sleep needs about a minute to wake, and asking more often does not wake it
         * sooner.
         */
        val MAX_BACKOFF: Duration = 60.seconds

        fun nextBackoff(last: Duration): Duration =
            (maxOf(last, POLL_INTERVAL) * 2).coerceAtMost(MAX_BACKOFF)
    }
}
