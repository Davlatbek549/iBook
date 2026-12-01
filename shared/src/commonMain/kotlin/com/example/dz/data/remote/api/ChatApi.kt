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
 * who is not an accepted friend.
 */
interface ChatApi {
    suspend fun messages(friendId: String): List<MessageDto>
    suspend fun send(friendId: String, text: String): MessageDto
}

class KtorChatApi(private val client: HttpClient, private val baseUrl: String) : ChatApi {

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
