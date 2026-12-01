package com.example.dz.data.mapper

import com.example.dz.data.remote.api.NotificationDto
import com.example.dz.domain.model.AppNotification
import com.example.dz.domain.model.NotificationCategory

/** Between dz-server's notification JSON and [AppNotification]. */
object NotificationMapper {

    fun toDomain(dto: NotificationDto): AppNotification = AppNotification(
        id = dto.id,
        // A category this build does not know yet still lists, under All.
        category = NotificationCategory.entries.firstOrNull { it.name == dto.category } ?: NotificationCategory.Other,
        title = dto.title,
        message = dto.message,
        createdAt = dto.createdAt,
        isRead = dto.isRead,
    )
}
