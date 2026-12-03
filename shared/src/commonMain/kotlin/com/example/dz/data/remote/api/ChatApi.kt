package com.example.dz.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * dz-server's `/messages/{friendId}`: one thread, and sending into it. Both answer 404 for anyone
 * who is not an accepted friend. And `/chats`: one line per friend, with how many of their
 * messages the reader has not opened.
 */
interface ChatApi {
    /** Every accepted friend, with or without a message between you. Read-only on the server. */
    suspend fun chats(): List<ChatDto>

    suspend fun messages(friendId: String): List<MessageDto>
    suspend fun send(friendId: String, text: String): MessageDto
}

class KtorChatApi(private val client: HttpClient, private val baseUrl: String) : ChatApi {

    override suspend fun chats(): List<ChatDto> =
        client.get("$baseUrl/chats").body<ChatsResponseDto>().chats

    override suspend fun messages(friendId: String): List<MessageDto> =
        client.get("$baseUrl/messages/${friendId.encodeURLPathPart()}").body<MessagesResponseDto>().messages

    /** 201 with the stored message. */
    override suspend fun send(friendId: String, text: String): MessageDto =
        client.post("$baseUrl/messages/${friendId.encodeURLPathPart()}") {
            contentType(ContentType.Application.Json)
            setBody(SendMessageRequestDto(text))
        }.body()
}

@Serializable
data class ChatsResponseDto(val chats: List<ChatDto>)

@Serializable
data class ChatDto(
    val friend: ChatFriendDto,
    val lastMessage: MessageDto? = null,
    val unreadCount: Int = 0,
)

/** The server's `ChatFriendSummary`. */
@Serializable
data class ChatFriendDto(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
)

@Serializable
data class MessagesResponseDto(val messages: List<MessageDto>)

@Serializable
data class MessageDto(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val text: String,
    val createdAt: Instant,
    val readAt: Instant? = null,
)

@Serializable
data class SendMessageRequestDto(val text: String)
