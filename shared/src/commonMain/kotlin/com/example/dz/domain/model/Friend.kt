package com.example.dz.domain.model

import kotlin.time.Instant

data class Friend(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
    val currentBook: Book? = null,
    /** How far into [currentBook] they are, 1–99. Null exactly when [currentBook] is. */
    val currentBookProgressPercent: Int? = null,
    /** When they last turned a page of [currentBook]. Null for a book never opened past adding it. */
    val lastReadAt: Instant? = null,
)
