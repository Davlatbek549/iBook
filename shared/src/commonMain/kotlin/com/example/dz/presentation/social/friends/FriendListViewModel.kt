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
import com.example.dz.domain.usecase.social.RemoveFriendUseCase
import com.example.dz.domain.usecase.social.SetFriendPreferencesUseCase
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
    private val setFriendPreferences: SetFriendPreferencesUseCase,
    private val removeFriend: RemoveFriendUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(FriendListUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<FriendListEffect>()
    val effects = _effects.asSharedFlow()

    /** The first resume comes with the opening load; a later one is a return to the screen. */
    private var resumedBefore = false

    /** The cached lists are for opening on; after the first load they have nothing to add. */
    private var triedCache = false

    /**
     * Mutes and archives shown but not yet answered, per friend. A reload that lands meanwhile gets
     * them laid over what it brings, so a row never flickers back to its old flag.
     */
    private val pendingMuted = mutableMapOf<String, Pending>()
    private val pendingArchived = mutableMapOf<String, Pending>()

    /** Friends taken off the list whose delete hasn't been answered yet; a reload leaves them off. */
    private val pendingRemoved = mutableSetOf<String>()

    private var nextCallId = 0L
    private var nextFailureId = 0L

    /**
     * One flag's change on its way. [shown] is what the row shows meanwhile; [confirmed] is what
     * the server is known to hold, which a failure goes back to. Only the newest call for a flag
     * ([callId]) settles it: an older one answering late changes nothing the reader can see.
     */
    private data class Pending(val callId: Long, val shown: Boolean, val confirmed: Boolean)

    init {
        load()
    }

    fun onEvent(event: FriendListEvent) {
        when (event) {
            FriendListEvent.AddFriendClicked -> emitEffect(FriendListEffect.NavigateToInvite)
            FriendListEvent.RetryClicked -> load()
            is FriendListEvent.FriendClicked -> emitEffect(FriendListEffect.NavigateToChat(event.friendId))
            is FriendListEvent.FriendAvatarClicked -> emitEffect(FriendListEffect.NavigateToFriendDetail(event.friendId))
            is FriendListEvent.QueryChanged -> _uiState.update { it.copy(query = event.query) }
            FriendListEvent.ReviewRequestsClicked -> _uiState.update { it.copy(isReviewingRequests = true, requestError = null) }
            FriendListEvent.RequestsDismissed -> _uiState.update { it.copy(isReviewingRequests = false, requestError = null) }
            is FriendListEvent.AcceptRequestClicked -> answer(event.requestId) { acceptFriendRequest(it) }
            is FriendListEvent.DeclineRequestClicked -> answer(event.requestId) { declineFriendRequest(it) }
            is FriendListEvent.ArchiveToggled -> toggle(event.friendId, Flag.Archived)
            is FriendListEvent.MuteToggled -> toggle(event.friendId, Flag.Muted)
            is FriendListEvent.DeleteClicked -> _uiState.update { it.copy(confirmingRemovalId = event.friendId) }
            FriendListEvent.RemoveDismissed -> _uiState.update { it.copy(confirmingRemovalId = null) }
            FriendListEvent.RemoveConfirmed -> remove()
            FriendListEvent.ArchivedSectionToggled -> _uiState.update { it.copy(isArchivedExpanded = !it.isArchivedExpanded) }
            FriendListEvent.FailureShown -> _uiState.update { it.copy(failure = null) }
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
                    val friendRows = (friends as? AppResult.Success)?.data?.map { it.toFriendRowUi() }?.withPending()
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
                friends = friends?.map { it.toFriendRowUi() }?.withPending() ?: state.friends,
                requests = requests?.map { it.toFriendRequestUi() } ?: state.requests,
                unreadCounts = unread ?: state.unreadCounts,
            )
        }
    }

    private enum class Flag { Muted, Archived }

    /**
     * Mute or archive, shown at once and then sent. On failure the flag goes back to what the
     * server holds and the toast says so. A 404 means they are already not friends — someone
     * removed the other end — so the row goes, as it would have on the next load.
     */
    private fun toggle(friendId: String, flag: Flag) {
        val row = _uiState.value.friends.firstOrNull { it.id == friendId } ?: return
        val pending = if (flag == Flag.Muted) pendingMuted else pendingArchived
        val current = if (flag == Flag.Muted) row.muted else row.archived
        val target = !current
        val callId = nextCallId++
        pending[friendId] = Pending(callId = callId, shown = target, confirmed = pending[friendId]?.confirmed ?: current)
        setFlag(friendId, flag, target)

        viewModelScope.launch {
            val result = when (flag) {
                Flag.Muted -> setFriendPreferences(friendId, muted = target)
                Flag.Archived -> setFriendPreferences(friendId, archived = target)
            }
            val latest = pending[friendId]
            when {
                result is AppResult.Error && result.error == AppError.NotFound -> dropFriend(friendId)
                // A newer call for this flag is on its way and decides what the row shows. If this
                // one went through, the newer one's failure must go back to this value instead.
                latest == null || latest.callId != callId -> if (result is AppResult.Success && latest != null) {
                    pending[friendId] = latest.copy(confirmed = target)
                }
                result is AppResult.Success -> pending.remove(friendId)
                else -> {
                    pending.remove(friendId)
                    setFlag(friendId, flag, latest.confirmed)
                    fail(
                        name = row.name,
                        action = when (flag) {
                            Flag.Muted -> if (target) FriendAction.Mute else FriendAction.Unmute
                            Flag.Archived -> if (target) FriendAction.Archive else FriendAction.Unarchive
                        },
                    )
                }
            }
        }
    }

    /**
     * The confirmed delete: the row goes at once. On failure it comes back where it was; a 404 is
     * success, since they were already not friends.
     */
    private fun remove() {
        val friendId = _uiState.value.confirmingRemovalId ?: return
        val state = _uiState.value
        val index = state.friends.indexOfFirst { it.id == friendId }
        val row = state.friends.getOrNull(index)
        _uiState.update { it.copy(confirmingRemovalId = null) }
        if (row == null || friendId in pendingRemoved) return

        pendingRemoved += friendId
        _uiState.update { it.copy(friends = it.friends.filterNot { friend -> friend.id == friendId }) }

        viewModelScope.launch {
            val result = removeFriend(friendId)
            pendingRemoved -= friendId
            if (result is AppResult.Error && result.error != AppError.NotFound) {
                _uiState.update { now ->
                    if (now.friends.any { it.id == friendId }) now
                    else now.copy(friends = now.friends.toMutableList().apply { add(index.coerceAtMost(size), row) })
                }
                fail(name = row.name, action = FriendAction.Remove)
            } else {
                pendingMuted.remove(friendId)
                pendingArchived.remove(friendId)
            }
        }
    }

    private fun dropFriend(friendId: String) {
        pendingMuted.remove(friendId)
        pendingArchived.remove(friendId)
        _uiState.update { state ->
            state.copy(
                friends = state.friends.filterNot { it.id == friendId },
                confirmingRemovalId = state.confirmingRemovalId.takeUnless { it == friendId },
            )
        }
    }

    private fun setFlag(friendId: String, flag: Flag, value: Boolean) {
        _uiState.update { state ->
            state.copy(friends = state.friends.map {
                when {
                    it.id != friendId -> it
                    flag == Flag.Muted -> it.copy(muted = value)
                    else -> it.copy(archived = value)
                }
            })
        }
    }

    private fun fail(name: String, action: FriendAction) {
        _uiState.update { it.copy(failure = FriendActionFailure(id = nextFailureId++, action = action, friendName = name)) }
    }

    /** What the server or the cache sent, with the changes still on their way laid over it. */
    private fun List<FriendRowUi>.withPending(): List<FriendRowUi> =
        filterNot { it.id in pendingRemoved }.map { row ->
            row.copy(
                muted = pendingMuted[row.id]?.shown ?: row.muted,
                archived = pendingArchived[row.id]?.shown ?: row.archived,
            )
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
