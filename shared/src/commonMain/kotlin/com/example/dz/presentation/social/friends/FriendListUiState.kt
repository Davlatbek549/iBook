package com.example.dz.presentation.social.friends

import com.example.dz.domain.model.Friend

data class FriendListUiState(
    val query: String = "",
    val friends: List<FriendRowUi> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    /** Search narrows the list already loaded; the server has no search over friends. */
    private val filtered: List<FriendRowUi>
        get() = friends.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    // The server's `currentBook` is the friend's most recent unfinished book, so having one is
    // what "reading now" means — the one split the contract supports.
    val readingNow: List<FriendRowUi> get() = filtered.filter { it.currentBookTitle != null }
    val quietLately: List<FriendRowUi> get() = filtered.filter { it.currentBookTitle == null }

    /** Nothing loaded yet and nothing to show instead — the first load, not a reload. */
    val isFirstLoad: Boolean get() = isLoading && friends.isEmpty()

    /** A failed load with nothing from an earlier one to fall back on. */
    val showsError: Boolean get() = errorMessage != null && friends.isEmpty()

    /** Load finished, no error, nothing there — the handoff's cue to hand off to NoFriends. */
    val isEmpty: Boolean get() = !isLoading && errorMessage == null && friends.isEmpty()
}

data class FriendRowUi(
    val id: String,
    val name: String,
    val currentBookTitle: String?,
    val avatarUrl: String? = null,
    /** When they last read [currentBookTitle], for the row's "2h ago". Only reading-now rows have one. */
    val lastReadAtMillis: Long? = null,
)

fun Friend.toFriendRowUi(): FriendRowUi =
    FriendRowUi(
        id = id,
        name = name,
        currentBookTitle = currentBook?.title,
        avatarUrl = avatarUrl,
        lastReadAtMillis = lastReadAt?.toEpochMilliseconds(),
    )
