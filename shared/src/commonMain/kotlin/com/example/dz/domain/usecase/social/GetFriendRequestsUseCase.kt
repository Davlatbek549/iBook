package com.example.dz.domain.usecase.social

import com.example.dz.domain.repository.SocialRepository

class GetFriendRequestsUseCase(
    private val repository: SocialRepository
) {
    suspend operator fun invoke() = repository.getFriendRequests()

    /** Last known, to show while [invoke] asks the server. */
    suspend fun cached() = repository.getCachedFriendRequests()
}
