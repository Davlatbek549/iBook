package com.example.dz.domain.model

@kotlinx.serialization.Serializable
data class LibraryBook(
    val book: Book,
    val progressPercent: Int = 0,
    val isDownloaded: Boolean = false,
    val isFavorite: Boolean = false,
    /**
     * Epoch millis of the last reading progress saved for it, on any device; null if it has
     * never been read. Keep going and Your shelf put the most recent first.
     */
    val lastReadAt: Long? = null,
)
