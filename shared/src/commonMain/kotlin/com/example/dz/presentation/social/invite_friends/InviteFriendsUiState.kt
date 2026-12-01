package com.example.dz.presentation.social.invite_friends

import com.example.dz.domain.model.SocialUser

data class InviteFriendsUiState(
    val referralLink: String = "dz.app/amelia",
    /** The frame's "Already on dz": real accounts from dz-server's `/friends/suggested`. */
    val suggestions: List<SuggestedReaderUi> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val isFirstLoad: Boolean get() = isLoading && suggestions.isEmpty()
    val showsError: Boolean get() = errorMessage != null && suggestions.isEmpty()

    /** Loaded, and nobody on dz the reader is not already connected to. */
    val hasNoSuggestions: Boolean get() = !isLoading && errorMessage == null && suggestions.isEmpty()
}

/** Where asking one reader to be friends has got to. */
enum class AddStatus {
    /** Not asked yet: the row offers Add. */
    Idle,
    Sending,

    /** Asked — now, or before (the server answered "already pending"). */
    Requested,

    /** The server says they are friends already; nothing to add. */
    Friends,

    /** The request did not go through. The row offers Add again. */
    Failed,
}

data class SuggestedReaderUi(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val status: AddStatus = AddStatus.Idle,
)

fun SocialUser.toSuggestedReaderUi(): SuggestedReaderUi =
    SuggestedReaderUi(id = id, name = name, avatarUrl = avatarUrl)
