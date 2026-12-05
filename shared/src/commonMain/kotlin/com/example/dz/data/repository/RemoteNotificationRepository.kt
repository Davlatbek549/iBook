package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.SocialCache
import com.example.dz.data.mapper.NotificationMapper
import com.example.dz.data.remote.api.NotificationApi
import com.example.dz.data.remote.api.NotificationDto
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.AppNotification
import com.example.dz.domain.repository.NotificationRepository
import kotlinx.serialization.builtins.ListSerializer

/**
 * The reader's notifications, from dz-server, where read state lives too. The last feed is kept
 * in [cache], per account, and a notification marked read is marked in that copy as well, so the
 * next opening does not show a dot the reader already cleared.
 */
class RemoteNotificationRepository(
    private val api: NotificationApi,
    private val cache: SocialCache? = null,
) : NotificationRepository {

    override suspend fun getNotifications(): AppResult<List<AppNotification>> {
        val account = cache?.account()
        return runRemote { api.notifications() }
            .alsoKeep { cache?.write(account, SocialCache.NOTIFICATIONS, NOTIFICATIONS, it) }
            .mapList(NotificationMapper::toDomain)
    }

    override suspend fun getCachedNotifications(): List<AppNotification>? =
        cache?.read(SocialCache.NOTIFICATIONS, NOTIFICATIONS)?.map(NotificationMapper::toDomain)

    override suspend fun markAsRead(notificationId: String): AppResult<AppNotification> =
        when (val result = runRemote { api.markAsRead(notificationId) }) {
            is AppResult.Success -> {
                cache?.update(SocialCache.NOTIFICATIONS, NOTIFICATIONS) { kept ->
                    kept.map { if (it.id == result.data.id) result.data else it }
                }
                AppResult.Success(NotificationMapper.toDomain(result.data))
            }
            is AppResult.Error -> result
        }

    private companion object {
        val NOTIFICATIONS = ListSerializer(NotificationDto.serializer())
    }
}
