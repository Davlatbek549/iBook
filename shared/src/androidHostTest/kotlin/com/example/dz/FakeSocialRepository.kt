package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Friend
import com.example.dz.domain.repository.SocialRepository

/** Answers with whatever the test set; counts the friend-list loads. */
internal class FakeSocialRepository(
    var friends: AppResult<List<Friend>> = AppResult.Success(emptyList()),
) : SocialRepository {
    var friendLoads = 0

    override suspend fun getFriends(): AppResult<List<Friend>> {
        friendLoads++
        return friends
    }

    override suspend fun getFriendDetails(friendId: String): AppResult<Friend> =
        (friends as? AppResult.Success)?.data?.firstOrNull { it.id == friendId }
            ?.let { AppResult.Success(it) }
            ?: AppResult.Error(AppError.NotFound)

    override suspend fun inviteFriend(contactId: String): AppResult<Unit> = AppResult.Success(Unit)
}
