package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.AppNotification

interface NotificationRepository {
    suspend fun getNotifications(): AppResult<List<AppNotification>>

    /** The last feed the server sent this account, with any marked read since. Null when there is none. */
    suspend fun getCachedNotifications(): List<AppNotification>? = null
    suspend fun markAsRead(notificationId: String): AppResult<AppNotification>
}
