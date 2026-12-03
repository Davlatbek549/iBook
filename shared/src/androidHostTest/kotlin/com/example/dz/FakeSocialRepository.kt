package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser
import com.example.dz.domain.repository.SocialRepository

/** Answers with whatever the test set; counts the loads and records every answer to a request. */
internal class FakeSocialRepository(
    var friends: AppResult<List<Friend>> = AppResult.Success(emptyList()),
    var requests: AppResult<List<FriendRequest>> = AppResult.Success(emptyList()),
    var suggested: AppResult<List<SocialUser>> = AppResult.Success(emptyList()),
) : SocialRepository {
    /** Every friend request sent, by the id it was sent to. */
    val requestsSent = mutableListOf<String>()

    /** What sending a friend request answers with. */
    var sendAnswer: AppResult<Unit> = AppResult.Success(Unit)
    var suggestedLoads = 0

    var friendLoads = 0
    var requestLoads = 0
    val answered = mutableListOf<String>()

    /** What the next accept or decline answers with; success moves the requester into [friends]. */
    var answer: AppResult<Unit> = AppResult.Success(Unit)

    /** What the device kept from last time; null is nothing kept. */
    var cachedFriends: List<Friend>? = null
    var cachedRequests: List<FriendRequest>? = null

    /** When set, loading friends waits on it — a server still waking up. */
    var friendsGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    override suspend fun getFriends(): AppResult<List<Friend>> {
        friendLoads++
        friendsGate?.await()
        return friends
    }

    override suspend fun getCachedFriends(): List<Friend>? = cachedFriends
    override suspend fun getCachedFriendRequests(): List<FriendRequest>? = cachedRequests

    override suspend fun getFriendDetails(friendId: String): AppResult<Friend> =
        (friends as? AppResult.Success)?.data?.firstOrNull { it.id == friendId }
            ?.let { AppResult.Success(it) }
            ?: AppResult.Error(AppError.NotFound)

    override suspend fun getSuggestedReaders(): AppResult<List<SocialUser>> {
        suggestedLoads++
        return suggested
    }

    override suspend fun sendFriendRequest(userId: String): AppResult<Unit> {
        requestsSent += userId
        return sendAnswer
    }

    override suspend fun getFriendRequests(): AppResult<List<FriendRequest>> {
        requestLoads++
        return requests
    }

    override suspend fun acceptFriendRequest(requestId: String): AppResult<Friend> {
        answered += "accept:$requestId"
        val request = resolve(requestId) ?: return AppResult.Error((answer as AppResult.Error).error)
        val friend = Friend(request.from.id, request.from.name)
        friends = AppResult.Success((friends as? AppResult.Success)?.data.orEmpty() + friend)
        return AppResult.Success(friend)
    }

    override suspend fun declineFriendRequest(requestId: String): AppResult<Unit> {
        answered += "decline:$requestId"
        resolve(requestId) ?: return AppResult.Error((answer as AppResult.Error).error)
        return AppResult.Success(Unit)
    }

    /** On success, takes the request out of [requests] the way the server does. */
    private fun resolve(requestId: String): FriendRequest? {
        if (answer is AppResult.Error) return null
        val pending = (requests as? AppResult.Success)?.data.orEmpty()
        val request = pending.first { it.id == requestId }
        requests = AppResult.Success(pending - request)
        return request
    }
}
