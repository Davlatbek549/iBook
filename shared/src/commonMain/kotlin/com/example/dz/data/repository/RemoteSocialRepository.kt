package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.mapper.SocialMapper
import com.example.dz.data.remote.api.SocialApi
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser
import com.example.dz.domain.repository.SocialRepository

/**
 * Friends, straight from dz-server. Nothing is kept on the device or in memory between calls, so
 * there is nothing to clear when the account changes: the next call carries the new account's
 * token and answers with that account's friends.
 */
class RemoteSocialRepository(
    private val api: SocialApi,
) : SocialRepository {

    override suspend fun getFriends(): AppResult<List<Friend>> =
        runRemote { api.friends().map(SocialMapper::toDomain) }

    override suspend fun getFriendDetails(friendId: String): AppResult<Friend> =
        runRemote { SocialMapper.toDomain(api.friend(friendId)) }

    override suspend fun getFriendRequests(): AppResult<List<FriendRequest>> =
        runRemote { api.friendRequests().map(SocialMapper::toDomain) }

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
}
