package com.example.dz.presentation.notifications

sealed interface NotificationsEffect {
    data object NavigateBack : NotificationsEffect

    /**
     * A friends or chat notification was tapped. It opens the Friends list, not the friend or the
     * thread: a notification carries no id for the person it is about, only its text.
     */
    data object NavigateToFriends : NotificationsEffect
}
