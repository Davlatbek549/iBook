package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.LocalDataSource
import com.example.dz.data.local.SocialCache
import com.example.dz.data.mapper.ChatMapper
import com.example.dz.data.remote.api.ChatApi
import com.example.dz.data.remote.api.ChatDto
import com.example.dz.data.remote.api.MessageDto
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.ChatSummary
import com.example.dz.domain.model.Message
import com.example.dz.domain.repository.ChatRepository
import kotlinx.serialization.builtins.ListSerializer

/**
 * Threads from dz-server. The session is read only to tell the reader's messages from their
 * friend's, and is read per call so a different account signed in since is the one asked about.
 * The chats overview and the newest of each thread fetched are kept in [cache], per account.
 */
class RemoteChatRepository(
    private val api: ChatApi,
    private val local: LocalDataSource,
    private val cache: SocialCache? = null,
) : ChatRepository {

    override suspend fun getChats(): AppResult<List<ChatSummary>> {
        val account = cache?.account()
        val me = local.getUserId()
        return runRemote { api.chats() }
            .alsoKeep { cache?.write(account, SocialCache.CHATS, CHATS, it) }
            .mapList { ChatMapper.toDomain(it, me) }
    }

    override suspend fun getCachedChats(): List<ChatSummary>? {
        val me = local.getUserId()
        return cache?.read(SocialCache.CHATS, CHATS)?.map { ChatMapper.toDomain(it, me) }
    }

    override suspend fun getMessages(friendId: String): AppResult<List<Message>> {
        val account = cache?.account()
        val me = local.getUserId()
        return runRemote { api.messages(friendId) }
            .alsoKeep { cache?.write(account, SocialCache.thread(friendId), MESSAGES, it.takeLast(SocialCache.THREAD_MESSAGES)) }
            .mapList { ChatMapper.toDomain(it, me) }
    }

    override suspend fun getCachedMessages(friendId: String): List<Message>? {
        val me = local.getUserId()
        return cache?.read(SocialCache.thread(friendId), MESSAGES)?.map { ChatMapper.toDomain(it, me) }
    }

    override suspend fun sendMessage(friendId: String, text: String): AppResult<Message> {
        val me = local.getUserId()
        return runRemote { ChatMapper.toDomain(api.send(friendId, text), me) }
    }

    private companion object {
        val CHATS = ListSerializer(ChatDto.serializer())
        val MESSAGES = ListSerializer(MessageDto.serializer())
    }
}
