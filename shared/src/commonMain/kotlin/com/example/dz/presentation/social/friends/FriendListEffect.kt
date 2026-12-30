package com.example.dz.presentation.social.friends

sealed interface FriendListEffect {
    data object NavigateToInvite : FriendListEffect
    data class NavigateToChat(val friendId: String) : FriendListEffect
    data class NavigateToFriendDetail(val friendId: String) : FriendListEffect
}
