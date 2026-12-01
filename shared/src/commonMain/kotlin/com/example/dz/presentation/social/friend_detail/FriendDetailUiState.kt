package com.example.dz.presentation.social.friend_detail

import com.example.dz.domain.model.Friend

/**
 * Only what dz-server's `FriendResponse` carries: who they are and what they are reading, with how
 * far in. Nothing else the frame draws — books this year, a streak, when the friendship started,
 * shelves in common — has a source, so none of it is held here to be shown.
 */
data class FriendDetailUiState(
    val friendId: String = "",
    val name: String = "",
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
    val currentBookTitle: String? = null,
    val currentBookAuthor: String? = null,
    val currentBookCoverUrl: String? = null,
    /** 1–99, from the server's `progressPercent`. Null when nothing is being read. */
    val currentBookProgressPercent: Int? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val avatarInitial: String get() = name.trim().firstOrNull()?.uppercase() ?: "?"
    val firstName: String get() = name.substringBefore(' ').ifBlank { name }

    /** Loaded: there is a friend to show. */
    val isLoaded: Boolean get() = name.isNotBlank()
}

fun Friend.toFriendDetailUiState(): FriendDetailUiState =
    FriendDetailUiState(
        friendId = id,
        name = name,
        avatarUrl = avatarUrl,
        isOnline = isOnline,
        currentBookTitle = currentBook?.title,
        currentBookAuthor = currentBook?.authors?.firstOrNull()?.name,
        currentBookCoverUrl = currentBook?.coverUrl,
        currentBookProgressPercent = currentBookProgressPercent,
    )
