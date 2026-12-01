package com.example.dz.presentation.social.invite_friends

sealed interface InviteFriendsEvent {
    data object BackClicked : InviteFriendsEvent
    data object ShareClicked : InviteFriendsEvent
    data object RetryClicked : InviteFriendsEvent

    /** Add on an "Already on dz" row: send that reader a friend request. */
    data class AddClicked(val userId: String) : InviteFriendsEvent
}
