package com.example.dz.domain.usecase.social

import com.example.dz.domain.repository.SocialRepository

class SendFriendRequestUseCase(
    private val repository: SocialRepository
) {
    suspend operator fun invoke(userId: String) = repository.sendFriendRequest(userId)
}
