package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser

interface SocialRepository {
    suspend fun getFriends(): AppResult<List<Friend>>

    /** The last friends the server sent this account, to show while asking again. Null when there are none. */
    suspend fun getCachedFriends(): List<Friend>? = null
    suspend fun getFriendDetails(friendId: String): AppResult<Friend>

    /** Requests waiting on the reader, newest first. */
    suspend fun getFriendRequests(): AppResult<List<FriendRequest>>

    /** The last requests the server sent this account. Null when there are none. */
    suspend fun getCachedFriendRequests(): List<FriendRequest>? = null

    /** Answers with the new friend. */
    suspend fun acceptFriendRequest(requestId: String): AppResult<Friend>
    suspend fun declineFriendRequest(requestId: String): AppResult<Unit>

    /** Readers already on dz the reader could add: no friendship and no request either way. */
    suspend fun getSuggestedReaders(): AppResult<List<SocialUser>>

    /** Asks [userId] to be friends. "Already asked" and "already friends" are [AppError.FriendRequest]. */
    suspend fun sendFriendRequest(userId: String): AppResult<Unit>
}
