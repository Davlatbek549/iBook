package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.LocalDataSource
import com.example.dz.data.mapper.ChatMapper
import com.example.dz.data.remote.api.ChatApi
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.model.Message
import com.example.dz.domain.repository.ChatRepository

/**
 * Threads straight from dz-server. Nothing is kept between calls; the session is read only to tell
 * the reader's messages from their friend's, and is read per call so a different account signed
 * in since is the one asked about.
 */
class RemoteChatRepository(
    private val api: ChatApi,
    private val local: LocalDataSource,
) : ChatRepository {

    override suspend fun getChats(): AppResult<List<ChatSummary>> {
        val me = local.getUserId()
        return runRemote { api.chats().map { ChatMapper.toDomain(it, me) } }
    }

    override suspend fun getMessages(friendId: String): AppResult<List<Message>> {
        val me = local.getUserId()
        return runRemote { api.messages(friendId).map { ChatMapper.toDomain(it, me) } }
    }

    override suspend fun sendMessage(friendId: String, text: String): AppResult<Message> {
        val me = local.getUserId()
        return runRemote { ChatMapper.toDomain(api.send(friendId, text), me) }
    }
}
