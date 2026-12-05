package com.example.dz.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.core.time.localDayKey
import com.example.dz.domain.model.NotificationCategory
import com.example.dz.domain.usecase.notification.GetNotificationsUseCase
import com.example.dz.domain.usecase.notification.MarkNotificationAsReadUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class NotificationsViewModel(
    private val getNotifications: GetNotificationsUseCase,
    private val markAsRead: MarkNotificationAsReadUseCase,
    /** What "today" is measured from. Tests pass a fixed clock. */
    private val now: () -> Long = ::currentEpochMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(NotificationsUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<NotificationsEffect>()
    val effects = _effects.asSharedFlow()

    init {
        load()
    }

    fun onEvent(event: NotificationsEvent) {
        when (event) {
            NotificationsEvent.BackClicked -> emitEffect(NotificationsEffect.NavigateBack)
            NotificationsEvent.MarkAllReadClicked -> markAllRead()
            NotificationsEvent.RetryClicked -> load()
            is NotificationsEvent.FilterSelected -> _uiState.update { it.copy(filter = event.filter) }
            is NotificationsEvent.NotificationClicked -> onNotificationClicked(event.notificationId)
        }
    }

    /** The cached feed is for opening on; after the first load it has nothing to add. */
    private var triedCache = false

    /**
     * On opening, the feed as it was last time shows while the server is asked, and the server's
     * feed then takes its place. If the server cannot be reached the cached feed stays, and the
     * error only shows when there is nothing to fall back on.
     */
    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val fresh = async { getNotifications() }
            if (!triedCache) {
                triedCache = true
                getNotifications.cached()?.let { cached ->
                    _uiState.update {
                        if (it.items.isNotEmpty()) it else it.copy(
                            items = cached.map { notification -> notification.toNotificationUi() },
                            todayKey = localDayKey(now()),
                        )
                    }
                }
            }
            when (val result = fresh.await()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        items = result.data.map { notification -> notification.toNotificationUi() },
                        todayKey = localDayKey(now()),
                        isLoading = false,
                        errorMessage = null
                    )
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.error.toPresentationMessage())
                }
            }
        }
    }

    /**
     * The server marks one at a time, so this is one PATCH per unread notification, a few at a time
     * like Browse's genre counts — a long-unread feed must not open dozens of connections at once.
     *
     * Each row turns read when the server says it is, not before. If some fail, those stay unread
     * and the screen says how many could not be marked, so pressing the button again finishes the
     * job; the list is never left half-marked without a word.
     */
    private fun markAllRead() {
        val state = _uiState.value
        if (state.isMarkingAllRead) return
        val unreadIds = state.items.filter { it.unread }.map { it.id }
        if (unreadIds.isEmpty()) return
        _uiState.update { it.copy(isMarkingAllRead = true, markAllFailedCount = 0) }

        viewModelScope.launch {
            val permits = Semaphore(MARK_REQUESTS_AT_ONCE)
            val results = unreadIds.map { id ->
                async {
                    val result = permits.withPermit { markAsRead(id) }
                    if (result is AppResult.Success) setUnread(id, false)
                    result is AppResult.Success
                }
            }.awaitAll()
            _uiState.update { it.copy(isMarkingAllRead = false, markAllFailedCount = results.count { ok -> !ok }) }
        }
    }

    /**
     * Read at once, on the tap: the reader has seen it. If the server does not take it, the dot
     * comes back — it is still unread there, and will be on the next load.
     */
    private fun onNotificationClicked(notificationId: String) {
        val item = _uiState.value.items.firstOrNull { it.id == notificationId } ?: return
        if (item.unread) {
            setUnread(notificationId, false)
            viewModelScope.launch {
                if (markAsRead(notificationId) is AppResult.Error) setUnread(notificationId, true)
            }
        }
        if (item.category == NotificationCategory.Friends || item.category == NotificationCategory.Chat) {
            emitEffect(NotificationsEffect.NavigateToFriends)
        }
    }

    private fun setUnread(notificationId: String, unread: Boolean) {
        _uiState.update { state ->
            state.copy(items = state.items.map { if (it.id == notificationId) it.copy(unread = unread) else it })
        }
    }

    private fun emitEffect(effect: NotificationsEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }

    private companion object {
        const val MARK_REQUESTS_AT_ONCE = 4
    }
}
