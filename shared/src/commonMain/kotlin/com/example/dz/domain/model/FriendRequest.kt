package com.example.dz.domain.model

import kotlin.time.Instant

/** Another dz reader, as little of them as the social endpoints share: who, and their photo. */
data class SocialUser(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
)

/** A pending request someone sent the reader. Accepting it makes [from] a [Friend]. */
data class FriendRequest(
    val id: String,
    val from: SocialUser,
    val sentAt: Instant,
)
