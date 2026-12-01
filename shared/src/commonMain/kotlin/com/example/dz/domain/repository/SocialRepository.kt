package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest

interface SocialRepository {
    suspend fun getFriends(): AppResult<List<Friend>>
    suspend fun getFriendDetails(friendId: String): AppResult<Friend>
    suspend fun inviteFriend(contactId: String): AppResult<Unit>

    /** Requests waiting on the reader, newest first. */
    suspend fun getFriendRequests(): AppResult<List<FriendRequest>>

    /** Answers with the new friend. */
    suspend fun acceptFriendRequest(requestId: String): AppResult<Friend>
    suspend fun declineFriendRequest(requestId: String): AppResult<Unit>
}
