package com.example.dz.domain.model

import kotlin.time.Instant

data class Message(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val text: String,
    /** When the server stored it — its `createdAt`. */
    val sentAt: Instant,
    /** When the recipient opened the thread with it in. Null while unread. */
    val readAt: Instant? = null,
    /** Sent by the signed-in reader, rather than to them. */
    val isMine: Boolean = false
) {
    companion object {
        /** dz-server refuses longer text (`@Size(max = 5000)`), so the composer stops there. */
        const val MAX_TEXT_LENGTH = 5000
    }
}
