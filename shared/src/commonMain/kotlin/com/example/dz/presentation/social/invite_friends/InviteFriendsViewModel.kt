package com.example.dz.presentation.social.invite_friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.usecase.social.GetSuggestedReadersUseCase
import com.example.dz.domain.usecase.social.SendFriendRequestUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InviteFriendsViewModel(
    private val getSuggestedReaders: GetSuggestedReadersUseCase,
    private val sendFriendRequest: SendFriendRequestUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(InviteFriendsUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<InviteFriendsEffect>()
    val effects = _effects.asSharedFlow()

    init {
        load()
    }

    fun onEvent(event: InviteFriendsEvent) {
        when (event) {
            InviteFriendsEvent.BackClicked -> emitEffect(InviteFriendsEffect.NavigateBack)
            InviteFriendsEvent.ShareClicked -> Unit
            InviteFriendsEvent.RetryClicked -> load()
            is InviteFriendsEvent.AddClicked -> add(event.userId)
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = getSuggestedReaders()) {
                is AppResult.Success -> _uiState.update { state ->
                    // A row already asked on this visit keeps saying so: the server stops
                    // suggesting someone once a request is pending, but a reload mid-visit should not
                    // make a reader who was just added vanish without a word.
                    val asked = state.suggestions.filter { it.status == AddStatus.Requested }
                    val fresh = result.data.map { it.toSuggestedReaderUi() }
                    state.copy(
                        suggestions = fresh + asked.filter { kept -> fresh.none { it.id == kept.id } },
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.error.toPresentationMessage())
                }
            }
        }
    }

    /**
     * Sends the request. "Already pending" is not a failure — someone already asked, which is what
     * the reader wanted — so the row says Requested either way; "already friends" says Friends.
     */
    private fun add(userId: String) {
        val row = _uiState.value.suggestions.firstOrNull { it.id == userId } ?: return
        if (row.status != AddStatus.Idle && row.status != AddStatus.Failed) return
        setStatus(userId, AddStatus.Sending)
        viewModelScope.launch {
            val status = when (val result = sendFriendRequest(userId)) {
                is AppResult.Success -> AddStatus.Requested
                is AppResult.Error -> when ((result.error as? AppError.FriendRequest)?.reason) {
                    AppError.FriendRequestReason.AlreadyPending -> AddStatus.Requested
                    AppError.FriendRequestReason.AlreadyFriends -> AddStatus.Friends
                    else -> AddStatus.Failed
                }
            }
            setStatus(userId, status)
        }
    }

    private fun setStatus(userId: String, status: AddStatus) {
        _uiState.update { state ->
            state.copy(suggestions = state.suggestions.map { if (it.id == userId) it.copy(status = status) else it })
        }
    }

    private fun emitEffect(effect: InviteFriendsEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
