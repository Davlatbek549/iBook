package com.example.dz.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** dz-server's `/notifications`: the reader's feed, newest first, and marking one read. */
interface NotificationApi {
    suspend fun notifications(): List<NotificationDto>

    /** Answers with the notification, now read. 404 for one that is not the reader's. */
    suspend fun markAsRead(notificationId: String): NotificationDto
}

class KtorNotificationApi(private val client: HttpClient, private val baseUrl: String) : NotificationApi {

    override suspend fun notifications(): List<NotificationDto> =
        client.get("$baseUrl/notifications").body<NotificationsResponseDto>().notifications

    override suspend fun markAsRead(notificationId: String): NotificationDto =
        client.patch("$baseUrl/notifications/${notificationId.encodeURLPathPart()}/read").body()
}

@Serializable
data class NotificationsResponseDto(val notifications: List<NotificationDto>)

@Serializable
data class NotificationDto(
    val id: String,
    /** `Friends`, `Chat`, `Goals`, `Store` or `Other` — kept a string so a new one is not a crash. */
    val category: String,
    val title: String,
    val message: String,
    val isRead: Boolean,
    val createdAt: Instant,
)
