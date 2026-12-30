package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.SocialCache
import com.example.dz.data.mapper.SocialMapper
import com.example.dz.data.remote.api.FriendDto
import com.example.dz.data.remote.api.FriendRequestDto
import com.example.dz.data.remote.api.SocialApi
import com.example.dz.data.remote.api.UpdateFriendDto
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser
import com.example.dz.domain.repository.SocialRepository
import kotlinx.serialization.builtins.ListSerializer

/**
 * Friends from dz-server. Every answer to the friends list and the requests is also kept in
 * [cache], per account, for the screen to open on next time; the server's answer is always the
 * one returned. Without a cache, nothing is kept.
 */
class RemoteSocialRepository(
    private val api: SocialApi,
    private val cache: SocialCache? = null,
) : SocialRepository {

    override suspend fun getFriends(): AppResult<List<Friend>> {
        val account = cache?.account()
        return runRemote { api.friends() }
            .alsoKeep { cache?.write(account, SocialCache.FRIENDS, FRIENDS, it) }
            .mapList(SocialMapper::toDomain)
    }

    override suspend fun getCachedFriends(): List<Friend>? =
        cache?.read(SocialCache.FRIENDS, FRIENDS)?.map(SocialMapper::toDomain)

    override suspend fun getFriendDetails(friendId: String): AppResult<Friend> =
        runRemote { SocialMapper.toDomain(api.friend(friendId)) }

    override suspend fun getFriendRequests(): AppResult<List<FriendRequest>> {
        val account = cache?.account()
        return runRemote { api.friendRequests() }
            .alsoKeep { cache?.write(account, SocialCache.FRIEND_REQUESTS, REQUESTS, it) }
            .mapList(SocialMapper::toDomain)
    }

    override suspend fun getCachedFriendRequests(): List<FriendRequest>? =
        cache?.read(SocialCache.FRIEND_REQUESTS, REQUESTS)?.map(SocialMapper::toDomain)

    override suspend fun acceptFriendRequest(requestId: String): AppResult<Friend> =
        runRemote { SocialMapper.toDomain(api.acceptRequest(requestId)) }

    override suspend fun declineFriendRequest(requestId: String): AppResult<Unit> =
        runRemote { api.declineRequest(requestId) }

    override suspend fun getSuggestedReaders(): AppResult<List<SocialUser>> =
        runRemote { api.suggested().map(SocialMapper::toDomain) }

    override suspend fun sendFriendRequest(userId: String): AppResult<Unit> =
        runRemote { api.sendRequest(userId) }.let { result ->
            when (result) {
                is AppResult.Success -> AppResult.Success(Unit)
                is AppResult.Error -> result
            }
        }

    /**
     * The cached list is changed to match, so the screen doesn't open on the old flags next time
     * before the server has been asked.
     */
    override suspend fun setFriendPreferences(friendId: String, muted: Boolean?, archived: Boolean?): AppResult<Friend> =
        runRemote { api.updateFriend(friendId, UpdateFriendDto(muted = muted, archived = archived)) }
            .alsoKeep { updated ->
                cache?.update(SocialCache.FRIENDS, FRIENDS) { list -> list.map { if (it.id == friendId) updated else it } }
            }
            .let { result ->
                when (result) {
                    is AppResult.Success -> AppResult.Success(SocialMapper.toDomain(result.data))
                    is AppResult.Error -> result
                }
            }

    /** Gone from the cached list too, so the next opening doesn't show them for a moment. */
    override suspend fun removeFriend(friendId: String): AppResult<Unit> =
        runRemote { api.removeFriend(friendId) }
            .alsoKeep { cache?.update(SocialCache.FRIENDS, FRIENDS) { list -> list.filterNot { it.id == friendId } } }

    private companion object {
        val FRIENDS = ListSerializer(FriendDto.serializer())
        val REQUESTS = ListSerializer(FriendRequestDto.serializer())
    }
}

/** Runs [keep] with what the server answered, when it answered. */
internal suspend inline fun <T> AppResult<T>.alsoKeep(keep: (T) -> Unit): AppResult<T> {
    if (this is AppResult.Success) keep(data)
    return this
}

internal inline fun <T, R> AppResult<List<T>>.mapList(transform: (T) -> R): AppResult<List<R>> = when (this) {
    is AppResult.Success -> AppResult.Success(data.map(transform))
    is AppResult.Error -> this
}
