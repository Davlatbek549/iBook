package com.example.dz.presentation.social.friends

import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest

data class FriendListUiState(
    val query: String = "",
    val friends: List<FriendRowUi> = emptyList(),
    /** Requests waiting on the reader, newest first — the banner and the Review sheet. */
    val requests: List<FriendRequestUi> = emptyList(),
    val isReviewingRequests: Boolean = false,
    /** Requests with an accept or decline on its way, whose buttons wait for the answer. */
    val answeringRequestIds: Set<String> = emptySet(),
    /** Why the last accept or decline failed, shown in the sheet. */
    val requestError: String? = null,
    /**
     * Unopened messages per friend id, from `/chats`. A friend not in it has none. Kept as it was
     * when a refresh fails: a count a minute old is closer to true than no count at all.
     */
    val unreadCounts: Map<String, Int> = emptyMap(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** The Archived section is open. Closed on every visit: the state starts fresh with the screen. */
    val isArchivedExpanded: Boolean = false,
    /** The friend whose Delete is waiting on the confirm dialog, or null when no dialog is up. */
    val confirmingRemovalId: String? = null,
    /** The last mute, archive or delete that didn't go through and was put back, for the toast. */
    val failure: FriendActionFailure? = null,
) {
    /** Search narrows the list already loaded; the server has no search over friends. */
    private val filtered: List<FriendRowUi>
        get() = friends.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    // The server's `currentBook` is the friend's most recent unfinished book, so having one is
    // what "reading now" means — the one split the contract supports.
    // Archived friends leave both of these for their own section at the bottom.
    val readingNow: List<FriendRowUi> get() = filtered.filter { !it.archived && it.currentBookTitle != null }
    val quietLately: List<FriendRowUi> get() = filtered.filter { !it.archived && it.currentBookTitle == null }

    /** Archived friends that match the search; the section's count is this list's size. */
    val archived: List<FriendRowUi> get() = filtered.filter { it.archived }

    /** The friend [confirmingRemovalId] names, while they are still in the list. */
    val confirmingRemoval: FriendRowUi? get() = confirmingRemovalId?.let { id -> friends.firstOrNull { it.id == id } }

    fun unreadFor(friendId: String): Int = unreadCounts[friendId] ?: 0

    /** Nothing loaded yet and nothing to show instead — the first load, not a reload. */
    val isFirstLoad: Boolean get() = isLoading && friends.isEmpty() && requests.isEmpty()

    /** A failed load with nothing from an earlier one to fall back on. */
    val showsError: Boolean get() = errorMessage != null && friends.isEmpty()

    /**
     * Load finished, no error, nothing there — the handoff's cue to hand off to NoFriends. A
     * waiting request counts as something: its banner is the way to a first friend.
     */
    val isEmpty: Boolean get() = !isLoading && errorMessage == null && friends.isEmpty() && requests.isEmpty()
}

data class FriendRowUi(
    val id: String,
    val name: String,
    val currentBookTitle: String?,
    val avatarUrl: String? = null,
    /** When they last read [currentBookTitle], for the row's "2h ago". Only reading-now rows have one. */
    val lastReadAtMillis: Long? = null,
    /** The reader muted them: a small marker by the name, and a grey unread badge. */
    val muted: Boolean = false,
    /** The reader archived them: they show only under Archived. */
    val archived: Boolean = false,
)

/** What the reader tried on a friend's row. */
enum class FriendAction { Archive, Unarchive, Mute, Unmute, Remove }

/**
 * A change that was shown at once, failed on the server and was put back. [id] tells two failures
 * of the same action on the same friend apart, so the toast shows again for the second.
 */
data class FriendActionFailure(
    val id: Long,
    val action: FriendAction,
    val friendName: String,
)

fun Friend.toFriendRowUi(): FriendRowUi =
    FriendRowUi(
        id = id,
        name = name,
        currentBookTitle = currentBook?.title,
        avatarUrl = avatarUrl,
        lastReadAtMillis = lastReadAt?.toEpochMilliseconds(),
        muted = muted,
        archived = archived,
    )

data class FriendRequestUi(
    val id: String,
    val fromId: String,
    val fromName: String,
    val fromAvatarUrl: String?,
    val sentAtMillis: Long,
)

fun FriendRequest.toFriendRequestUi(): FriendRequestUi =
    FriendRequestUi(
        id = id,
        fromId = from.id,
        fromName = from.name,
        fromAvatarUrl = from.avatarUrl,
        sentAtMillis = sentAt.toEpochMilliseconds(),
    )
