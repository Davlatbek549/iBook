package com.example.dz.domain.usecase.social

import com.example.dz.domain.repository.SocialRepository

class GetFriendDetailsUseCase(
    private val repository: SocialRepository
) {
    suspend operator fun invoke(friendId: String) = repository.getFriendDetails(friendId)

    /** The friend as the last friends list had them, to show while [invoke] asks the server. */
    suspend fun cached(friendId: String) = repository.getCachedFriends()?.firstOrNull { it.id == friendId }
}
