package com.example.dz.domain.usecase.social

import com.example.dz.domain.repository.SocialRepository

class DeclineFriendRequestUseCase(
    private val repository: SocialRepository
) {
    suspend operator fun invoke(requestId: String) = repository.declineFriendRequest(requestId)
}
