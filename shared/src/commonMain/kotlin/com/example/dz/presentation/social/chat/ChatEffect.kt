package com.example.dz.presentation.social.chat

sealed interface ChatEffect {
    data object NavigateBack : ChatEffect
    data class NavigateToFriendDetail(val friendId: String) : ChatEffect
}
