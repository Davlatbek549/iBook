package com.example.dz.domain.usecase.social

import com.example.dz.domain.repository.SocialRepository

class SetFriendPreferencesUseCase(
    private val repository: SocialRepository
) {
    suspend operator fun invoke(friendId: String, muted: Boolean? = null, archived: Boolean? = null) =
        repository.setFriendPreferences(friendId, muted = muted, archived = archived)
}
