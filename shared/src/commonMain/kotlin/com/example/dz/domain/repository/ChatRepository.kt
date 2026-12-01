package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Message

/**
 * One thread with one friend. The server's `/chats` overview is not read: nothing in the handoff
 * draws a list of conversations, so it waits for a screen that does.
 */
interface ChatRepository {
    /** Oldest first. Opening a thread marks the friend's messages in it read, on the server. */
    suspend fun getMessages(friendId: String): AppResult<List<Message>>
    suspend fun sendMessage(friendId: String, text: String): AppResult<Message>
}
