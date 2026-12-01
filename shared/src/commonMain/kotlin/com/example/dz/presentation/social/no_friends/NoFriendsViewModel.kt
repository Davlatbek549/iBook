package com.example.dz.presentation.social.no_friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.domain.usecase.social.GetSuggestedReadersUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NoFriendsViewModel(
    private val getSuggestedReaders: GetSuggestedReadersUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(NoFriendsUiState())
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<NoFriendsEffect>()
    val effects = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            // A failure leaves the teaser out; see NoFriendsUiState.
            val result = getSuggestedReaders()
            if (result is AppResult.Success) _uiState.update { it.copy(suggested = result.data) }
        }
    }

    fun onEvent(event: NoFriendsEvent) {
        when (event) {
            NoFriendsEvent.BackClicked -> emitEffect(NoFriendsEffect.NavigateBack)
            // The readers to add are on Invite; the Friends list would only bounce back here.
            NoFriendsEvent.FindFriendsClicked,
            NoFriendsEvent.TeaserClicked,
            NoFriendsEvent.InviteByLinkClicked -> emitEffect(NoFriendsEffect.NavigateToInvite)
        }
    }

    private fun emitEffect(effect: NoFriendsEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
