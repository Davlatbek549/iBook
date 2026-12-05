package com.example.dz.presentation.social.friends

sealed interface FriendListEvent {
    data object BackClicked : FriendListEvent
    data object AddFriendClicked : FriendListEvent
    data object RetryClicked : FriendListEvent
    data class QueryChanged(val query: String) : FriendListEvent
    data class FriendClicked(val friendId: String) : FriendListEvent
    data object ReviewRequestsClicked : FriendListEvent
    data object RequestsDismissed : FriendListEvent
    data class AcceptRequestClicked(val requestId: String) : FriendListEvent
    data class DeclineRequestClicked(val requestId: String) : FriendListEvent

    /** Back in front, after a chat or anywhere else: the unread counts may have changed. */
    data object ScreenResumed : FriendListEvent
}
