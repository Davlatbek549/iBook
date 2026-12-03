package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.model.Message

/** One thread with one friend, and the overview of all of them that the unread counts come from. */
interface ChatRepository {
    /** One per accepted friend, in the server's order. */
    suspend fun getChats(): AppResult<List<ChatSummary>>

    /** The last overview the server sent this account. Null when there is none. */
    suspend fun getCachedChats(): List<ChatSummary>? = null

    /** Oldest first. Opening a thread marks the friend's messages in it read, on the server. */
    suspend fun getMessages(friendId: String): AppResult<List<Message>>

    /** The newest of the thread as last fetched, oldest first. Null when it has never been fetched. */
    suspend fun getCachedMessages(friendId: String): List<Message>? = null
    suspend fun sendMessage(friendId: String, text: String): AppResult<Message>
}
