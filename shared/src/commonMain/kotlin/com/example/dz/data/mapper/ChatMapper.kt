package com.example.dz.data.mapper

import com.example.dz.data.remote.api.ChatDto
import com.example.dz.data.remote.api.MessageDto
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.model.Message

/** Between dz-server's message JSON and [Message]. */
object ChatMapper {

    /** [myId] is the signed-in reader's id: a message is theirs when they sent it. */
    fun toDomain(dto: MessageDto, myId: String?): Message = Message(
        id = dto.id,
        senderId = dto.senderId,
        recipientId = dto.recipientId,
        text = dto.text,
        sentAt = dto.createdAt,
        readAt = dto.readAt,
        isMine = myId != null && dto.senderId == myId,
    )

    fun toDomain(dto: ChatDto, myId: String?): ChatSummary = ChatSummary(
        friendId = dto.friend.id,
        friendName = dto.friend.name,
        lastMessage = dto.lastMessage?.let { toDomain(it, myId) },
        unreadCount = dto.unreadCount.coerceAtLeast(0),
    )
}
