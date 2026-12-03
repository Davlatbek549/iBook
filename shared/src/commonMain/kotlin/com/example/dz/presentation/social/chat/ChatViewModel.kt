package com.example.dz.presentation.social.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.domain.usecase.chat.GetMessagesUseCase
import com.example.dz.domain.usecase.chat.SendMessageUseCase
import com.example.dz.domain.usecase.social.GetFriendDetailsUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            coroutineScope {
                val messagesAsync = async { getMessages(friendId) }
                val friendAsync = async { getFriendDetails(friendId) }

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
                        // Anything still sending or failed stays after the stored thread: it is not
                        // stored yet, so the server's answer cannot contain it.
                        is AppResult.Success -> withFriend.copy(
                            messages = messagesResult.data.map { message -> message.toChatMessageUi() } +
                                it.messages.filter { message -> message.status != SendStatus.Sent },
                            errorMessage = null
                        )
                        is AppResult.Error -> withFriend.copy(errorMessage = messagesResult.error.toPresentationMessage())
                    }
                }
            }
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
        viewModelScope.launch {
            val result = sendMessage(friendId, pending.text)
            _uiState.update { state ->
                state.copy(
                    messages = state.messages.map { message ->
                        when {
                            message.id != pending.id -> message
                            result is AppResult.Success -> result.data.toChatMessageUi()
                            else -> message.copy(status = SendStatus.Failed)
                        }
                    }
                )
            }
        }
    }

    private fun emitEffect(effect: ChatEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
