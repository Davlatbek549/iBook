package com.example.dz.presentation.social.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.usecase.chat.GetChatsUseCase
import com.example.dz.domain.usecase.social.AcceptFriendRequestUseCase
import com.example.dz.domain.usecase.social.DeclineFriendRequestUseCase
import com.example.dz.domain.usecase.social.GetFriendRequestsUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class FriendListViewModel(
    private val getFriends: GetFriendsUseCase,
    private val getFriendRequests: GetFriendRequestsUseCase,
    private val acceptFriendRequest: AcceptFriendRequestUseCase,
    private val declineFriendRequest: DeclineFriendRequestUseCase,
    private val getChats: GetChatsUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(FriendListUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<FriendListEffect>()
    val effects = _effects.asSharedFlow()

    /** The first resume comes with the opening load; a later one is a return to the screen. */
    private var resumedBefore = false

    /** The cached lists are for opening on; after the first load they have nothing to add. */
    private var triedCache = false

    init {
        load()
    }

    fun onEvent(event: FriendListEvent) {
        when (event) {
            FriendListEvent.BackClicked -> emitEffect(FriendListEffect.NavigateBack)
            FriendListEvent.AddFriendClicked -> emitEffect(FriendListEffect.NavigateToInvite)
            FriendListEvent.RetryClicked -> load()
            is FriendListEvent.FriendClicked -> emitEffect(FriendListEffect.NavigateToFriendDetail(event.friendId))
            is FriendListEvent.QueryChanged -> _uiState.update { it.copy(query = event.query) }
            FriendListEvent.ReviewRequestsClicked -> _uiState.update { it.copy(isReviewingRequests = true, requestError = null) }
            FriendListEvent.RequestsDismissed -> _uiState.update { it.copy(isReviewingRequests = false, requestError = null) }
            is FriendListEvent.AcceptRequestClicked -> answer(event.requestId) { acceptFriendRequest(it) }
            is FriendListEvent.DeclineRequestClicked -> answer(event.requestId) { declineFriendRequest(it) }
            FriendListEvent.ScreenResumed -> {
                if (resumedBefore) refreshUnread()
                resumedBefore = true
            }
        }
    }

    /**
     * Friends and requests together, so the list and the banner always describe the same moment.
     *
     * A friends failure is the screen's error. A requests failure on its own only hides the banner —
     * the friends are still worth showing — unless there are no friends either: then "nobody here
     * yet" would be a guess, since a request may be waiting, so it counts as the screen's error too.
     *
     * The unread counts come along, and failing to get them is never the screen's error: a row
     * without a badge is still a correct row.
     *
     * On opening, what was cached last time is shown while the server is asked. A list that
     * fails to refresh keeps what it showed — friends, requests and counts alike — so the screen
     * still works offline; the error only shows when there is nothing to fall back on.
     */
    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            coroutineScope {
                val friendsAsync = async { getFriends() }
                val requestsAsync = async { getFriendRequests() }
                val chatsAsync = async { getChats() }
                if (!triedCache) {
                    triedCache = true
                    showCached()
                }
                val friends = friendsAsync.await()
                val requests = requestsAsync.await()
                val unread = chatsAsync.await().unreadCounts()

                _uiState.update { state ->
                    val friendRows = (friends as? AppResult.Success)?.data?.map { it.toFriendRowUi() }
                    val requestRows = (requests as? AppResult.Success)?.data?.map { it.toFriendRequestUi() }
                    val error = when {
                        friends is AppResult.Error -> friends.error
                        requests is AppResult.Error && friendRows.isNullOrEmpty() -> requests.error
                        else -> null
                    }
                    state.copy(
                        friends = friendRows ?: state.friends,
                        requests = requestRows ?: state.requests,
                        unreadCounts = unread ?: state.unreadCounts,
                        isLoading = false,
                        errorMessage = error?.toPresentationMessage(),
                        // Nothing left to review closes the sheet rather than leaving it open and empty.
                        isReviewingRequests = state.isReviewingRequests && !requestRows.isNullOrEmpty(),
                    )
                }
            }
        }
    }

    /**
     * Accept or decline, then reload both lists from the server rather than patching them here:
     * accepting moves someone from the banner into the list, and the server is the one that knows
     * what their current book is.
     */
    private fun answer(requestId: String, call: suspend (String) -> AppResult<*>) {
        if (requestId in _uiState.value.answeringRequestIds) return
        _uiState.update { it.copy(answeringRequestIds = it.answeringRequestIds + requestId, requestError = null) }
        viewModelScope.launch {
            val result = call(requestId)
            _uiState.update {
                it.copy(
                    answeringRequestIds = it.answeringRequestIds - requestId,
                    requestError = (result as? AppResult.Error)?.error?.toRequestMessage(),
                )
            }
            // Reloaded on failure too: a 404 means the request was already answered elsewhere, and
            // the banner should stop offering it.
            load()
        }
    }

    private suspend fun showCached() {
        val friends = getFriends.cached()
        val requests = getFriendRequests.cached()
        val unread = getChats.cached()?.let { AppResult.Success(it).unreadCounts() }
        if (friends == null && requests == null && unread == null) return
        _uiState.update { state ->
            // Only into an empty screen: an answer from the server that beat the cache wins.
            if (state.friends.isNotEmpty() || state.requests.isNotEmpty()) state else state.copy(
                friends = friends?.map { it.toFriendRowUi() } ?: state.friends,
                requests = requests?.map { it.toFriendRequestUi() } ?: state.requests,
                unreadCounts = unread ?: state.unreadCounts,
            )
        }
    }

    /**
     * Only the counts, quietly: opening a thread marks it read on the server, so coming back from
     * one is when a badge goes down. The friends themselves are not asked for again.
     */
    private fun refreshUnread() {
        viewModelScope.launch {
            val unread = getChats().unreadCounts() ?: return@launch
            _uiState.update { it.copy(unreadCounts = unread) }
        }
    }

    /** Friend id to unopened count, leaving out the friends with none. Null when `/chats` failed. */
    private fun AppResult<List<ChatSummary>>.unreadCounts(): Map<String, Int>? =
        (this as? AppResult.Success)?.data
            ?.filter { it.unreadCount > 0 }
            ?.associate { it.friendId to it.unreadCount }

    private fun AppError.toRequestMessage(): String = when (this) {
        AppError.NotFound -> "That request is no longer waiting — it may have been answered already."
        else -> toPresentationMessage()
    }

    private fun emitEffect(effect: FriendListEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
