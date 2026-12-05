package com.example.dz.domain.model

/** One friend's line in the reader's chats: the latest message either way, and how many of theirs are unopened. */
data class ChatSummary(
    val friendId: String,
    val friendName: String,
    val lastMessage: Message?,
    /** Messages from the friend the reader has not opened yet. Opening the thread clears it, on the server. */
    val unreadCount: Int,
)
