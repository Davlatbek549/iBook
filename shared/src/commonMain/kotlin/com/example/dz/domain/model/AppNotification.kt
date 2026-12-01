package com.example.dz.domain.model

import kotlin.time.Instant

/**
 * What a notification is about. [Chat] is its own value, not folded into [Friends]: both belong
 * under the Friends filter, but only a chat one is about a message.
 */
enum class NotificationCategory { Friends, Chat, Goals, Store, Other }

data class AppNotification(
    val id: String,
    val category: NotificationCategory,
    val title: String,
    val message: String,
    val createdAt: Instant,
    val isRead: Boolean = false
)
