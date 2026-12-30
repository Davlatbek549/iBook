package com.example.dz.presentation.social.friends

sealed interface FriendListEvent {
    data object AddFriendClicked : FriendListEvent
    data object RetryClicked : FriendListEvent
    data class QueryChanged(val query: String) : FriendListEvent

    /** The row: opens the chat with them. */
    data class FriendClicked(val friendId: String) : FriendListEvent

    /** The avatar on the row: opens their profile. */
    data class FriendAvatarClicked(val friendId: String) : FriendListEvent

    data object ReviewRequestsClicked : FriendListEvent
    data object RequestsDismissed : FriendListEvent
    data class AcceptRequestClicked(val requestId: String) : FriendListEvent
    data class DeclineRequestClicked(val requestId: String) : FriendListEvent

    /** Archive, or Unarchive for an archived friend: the swipe-left action or a full right swipe. */
    data class ArchiveToggled(val friendId: String) : FriendListEvent

    /** Mute, or Unmute for a muted friend. */
    data class MuteToggled(val friendId: String) : FriendListEvent

    /** Delete on a row only asks; nothing changes until [RemoveConfirmed]. */
    data class DeleteClicked(val friendId: String) : FriendListEvent
    data object RemoveConfirmed : FriendListEvent
    data object RemoveDismissed : FriendListEvent

    data object ArchivedSectionToggled : FriendListEvent

    /** The failure toast has been up long enough. */
    data object FailureShown : FriendListEvent

    /** Back in front, after a chat or anywhere else: the unread counts may have changed. */
    data object ScreenResumed : FriendListEvent
}
