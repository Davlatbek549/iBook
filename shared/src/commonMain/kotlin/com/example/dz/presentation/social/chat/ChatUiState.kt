package com.example.dz.presentation.social.chat

import com.example.dz.core.time.localDayKey
import com.example.dz.domain.model.Message

data class ChatUiState(
    val friendId: String = "",
    val friendName: String = "",
    val friendAvatarUrl: String? = null,
    val friendCurrentBookTitle: String? = null,
    val messages: List<ChatMessageUi> = emptyList(),
    val composerText: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val canSend: Boolean
        get() = composerText.isNotBlank() && composerText.trim().length <= Message.MAX_TEXT_LENGTH
    val firstName: String get() = friendName.substringBefore(' ').ifBlank { friendName }

    /** Nothing loaded yet — the first load, not a reload after a send. */
    val isFirstLoad: Boolean get() = isLoading && messages.isEmpty()

    /** A thread that failed to load and has nothing to show instead. */
    val showsError: Boolean get() = errorMessage != null && messages.isEmpty()
}

enum class SendStatus { Sent, Sending, Failed }

data class ChatMessageUi(
    val id: String,
    val text: String,
    val fromMe: Boolean,
    /** Epoch millis, bridged from the message's `Instant`; one still sending uses when it was tapped. */
    val sentAtMillis: Long,
    val status: SendStatus = SendStatus.Sent,
) {
    /** The reader's own calendar day it was sent on, for the day dividers. */
    val dayKey: Int get() = localDayKey(sentAtMillis)
}

fun Message.toChatMessageUi(): ChatMessageUi =
    ChatMessageUi(id = id, text = text, fromMe = isMine, sentAtMillis = sentAt.toEpochMilliseconds())

/**
 * The server's whole thread in place of the stored messages on screen — for opening the thread,
 * when what is shown may be a cached copy that is behind or holds only the newest part. Anything
 * still sending or failed stays last, as in [mergeThread], and [holdBackMine] means the same.
 */
internal fun replaceThread(
    onScreen: List<ChatMessageUi>,
    stored: List<ChatMessageUi>,
    holdBackMine: Boolean,
): List<ChatMessageUi> {
    val shownIds = onScreen.filter { it.status == SendStatus.Sent }.mapTo(HashSet()) { it.id }
    val unsent = onScreen.filter { it.status != SendStatus.Sent }
    return stored.filter { !(holdBackMine && it.fromMe && it.id !in shownIds) }.distinctBy { it.id } + unsent
}

/**
 * Folds a fresh copy of the stored thread into what is on screen, and only ever adds to it.
 *
 * Every stored message already shown stays where it is, and a message is never shown twice: the
 * server's id decides what is new. What is new goes after the stored messages already shown, and
 * anything still sending or failed stays last, untouched. The server cannot know about it yet, so
 * a message that failed is still there for the reader to retry, whatever the server answers.
 *
 * [holdBackMine] is for a send still in flight: one of the reader's own stored messages may be
 * that send, with its pending copy still on screen, and showing it now would show it twice. It
 * is left out until the send has answered, and the next fetch brings it.
 */
internal fun mergeThread(
    onScreen: List<ChatMessageUi>,
    stored: List<ChatMessageUi>,
    holdBackMine: Boolean,
): List<ChatMessageUi> {
    val shown = onScreen.filter { it.status == SendStatus.Sent }
    val unsent = onScreen.filter { it.status != SendStatus.Sent }
    val known = shown.mapTo(HashSet()) { it.id }
    val arrived = stored.filter { it.id !in known && !(holdBackMine && it.fromMe) }
        .distinctBy { it.id }
    return if (arrived.isEmpty()) onScreen else shown + arrived + unsent
}
