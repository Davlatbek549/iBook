package com.example.dz.presentation.notifications

import com.example.dz.core.time.localDayKey
import com.example.dz.domain.model.AppNotification
import com.example.dz.domain.model.NotificationCategory

enum class NotificationFilter { All, Friends, Goals, Store }

data class NotificationsUiState(
    val filter: NotificationFilter = NotificationFilter.All,
    val items: List<NotificationUi> = emptyList(),
    /** The reader's local day when the feed loaded; rows on it are Today. */
    val todayKey: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** Mark all read is working through the unread ones; the button waits. */
    val isMarkingAllRead: Boolean = false,
    /** How many the last Mark all read could not mark. Zero when it marked them all. */
    val markAllFailedCount: Int = 0,
) {
    val unreadCount: Int
        get() = items.count { it.unread }

    /** Friends shows chat notifications too — the server files both under the Friends filter. */
    val visibleItems: List<NotificationUi>
        get() = when (filter) {
            NotificationFilter.All -> items
            NotificationFilter.Friends -> items.filter {
                it.category == NotificationCategory.Friends || it.category == NotificationCategory.Chat
            }
            NotificationFilter.Goals -> items.filter { it.category == NotificationCategory.Goals }
            NotificationFilter.Store -> items.filter { it.category == NotificationCategory.Store }
        }

    val todayItems: List<NotificationUi> get() = visibleItems.filter { it.dayKey == todayKey }
    val earlierItems: List<NotificationUi> get() = visibleItems.filter { it.dayKey != todayKey }

    val isFirstLoad: Boolean get() = isLoading && items.isEmpty()
    val showsError: Boolean get() = errorMessage != null && items.isEmpty()

    /** Loaded, and nothing under the chosen filter. */
    val isEmpty: Boolean get() = !isLoading && errorMessage == null && visibleItems.isEmpty()
}

data class NotificationUi(
    val id: String,
    val title: String,
    val message: String,
    val category: NotificationCategory,
    /** Epoch millis, bridged from the notification's `createdAt`. */
    val createdAtMillis: Long,
    val unread: Boolean = false,
) {
    val dayKey: Int get() = localDayKey(createdAtMillis)
}

fun AppNotification.toNotificationUi(): NotificationUi =
    NotificationUi(
        id = id,
        title = title,
        message = message,
        category = category,
        createdAtMillis = createdAt.toEpochMilliseconds(),
        unread = !isRead,
    )
