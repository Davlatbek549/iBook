package com.example.dz.domain.usecase.chat

import com.example.dz.domain.repository.ChatRepository

class GetMessagesUseCase(
    private val repository: ChatRepository
) {
    suspend operator fun invoke(friendId: String) = repository.getMessages(friendId)

    /** Last known, to show while [invoke] asks the server. */
    suspend fun cached(friendId: String) = repository.getCachedMessages(friendId)
}
