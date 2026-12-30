package com.example.dz.presentation.home

sealed interface HomeEvent {
    data class BookClicked(val bookId: String) : HomeEvent
    data object KeepReadingClicked : HomeEvent
    data object PresenceClicked : HomeEvent

    /** A friend's row: opens the chat with them. */
    data class FriendClicked(val friendId: String) : HomeEvent

    /** The avatar on that row: opens their profile. */
    data class FriendAvatarClicked(val friendId: String) : HomeEvent
    data object GoalClicked : HomeEvent
    data class CategoryClicked(val categoryId: String) : HomeEvent

    /**
     * Home came back to the foreground. Only the on-device figures are re-read — minutes, the
     * shelf, the book in progress — because those are what reading changes. The catalogue is not
     * refetched on every return to the tab.
     */
    data object Resumed : HomeEvent

    /** The catalogue could not be loaded and nothing was saved to show instead; ask again. */
    data object RetryClicked : HomeEvent
    data object ProfileClicked : HomeEvent
}
