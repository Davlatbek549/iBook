package com.example.dz.presentation.social.no_friends

sealed interface NoFriendsEvent {
    data object BackClicked : NoFriendsEvent
    data object FindFriendsClicked : NoFriendsEvent
    data object InviteByLinkClicked : NoFriendsEvent

    /** The "readers already on dz" card. */
    data object TeaserClicked : NoFriendsEvent
}
