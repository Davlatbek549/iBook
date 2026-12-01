package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.mapper.NotificationMapper
import com.example.dz.data.remote.api.NotificationApi
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.AppNotification
import com.example.dz.domain.repository.NotificationRepository

/**
 * The reader's notifications, straight from dz-server. Read state lives there too, so nothing is
 * kept on the device and there is nothing to clear when the account changes.
 */
class RemoteNotificationRepository(
    private val api: NotificationApi,
) : NotificationRepository {

    override suspend fun getNotifications(): AppResult<List<AppNotification>> =
        runRemote { api.notifications().map(NotificationMapper::toDomain) }

    override suspend fun markAsRead(notificationId: String): AppResult<AppNotification> =
        runRemote { NotificationMapper.toDomain(api.markAsRead(notificationId)) }
}
