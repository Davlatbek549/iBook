package com.example.dz.presentation.social.chat

sealed interface ChatEvent {
    data object BackClicked : ChatEvent
    data object SendClicked : ChatEvent
    data object RetryLoadClicked : ChatEvent

    /** The header's avatar and name: who this thread is with. */
    data object FriendClicked : ChatEvent
    data class ComposerChanged(val text: String) : ChatEvent

    /** Send again a message that failed: [messageId] is the one still on screen marked "Not sent". */
    data class RetrySendClicked(val messageId: String) : ChatEvent
}
