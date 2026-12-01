package com.example.dz.presentation.social.no_friends

import com.example.dz.domain.model.SocialUser

/**
 * The frame's three avatars come from dz-server's `/friends/suggested`. They are a teaser for Find
 * friends, not the screen's content, so while they load, or if they fail, the screen is simply the
 * frame without them — never placeholder initials.
 */
data class NoFriendsUiState(
    val suggested: List<SocialUser> = emptyList(),
) {
    /** At most the three the frame draws. */
    val teaser: List<SocialUser> get() = suggested.take(3)
}
