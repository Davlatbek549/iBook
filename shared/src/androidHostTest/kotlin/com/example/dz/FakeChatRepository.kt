package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.model.Message
import com.example.dz.domain.repository.ChatRepository

/** `/chats` answering whatever the test set, counting how often it is asked. Threads are not used. */
internal class FakeChatRepository(
    var chats: AppResult<List<ChatSummary>> = AppResult.Success(emptyList()),
) : ChatRepository {
    var chatLoads = 0
    var cachedChats: List<ChatSummary>? = null

    override suspend fun getCachedChats(): List<ChatSummary>? = cachedChats

    override suspend fun getChats(): AppResult<List<ChatSummary>> {
        chatLoads++
        return chats
    }

    override suspend fun getMessages(friendId: String): AppResult<List<Message>> = AppResult.Error(AppError.Unknown())
    override suspend fun sendMessage(friendId: String, text: String): AppResult<Message> = AppResult.Error(AppError.Unknown())
}

/** One friend's line in `/chats` with [unread] unopened messages. */
internal fun unread(friendId: String, unread: Int) = ChatSummary(friendId, friendId, lastMessage = null, unreadCount = unread)
