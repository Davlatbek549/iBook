package com.example.dz.domain.usecase.chat

import com.example.dz.domain.repository.ChatRepository

class GetChatsUseCase(
    private val repository: ChatRepository
) {
    suspend operator fun invoke() = repository.getChats()

    /** Last known, to show while [invoke] asks the server. */
    suspend fun cached() = repository.getCachedChats()
}
