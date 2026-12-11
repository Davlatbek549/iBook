package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.LibraryBook
import com.example.dz.domain.model.ReadingProgress

interface LibraryRepository {
    /**
     * Puts [book] on the shelf, and leaves it alone if it is already there.
     *
     * Everything else here updates a row that has to exist first — [updateReadingProgress] writes
     * to nothing at all if the book was never shelved — so this is what opens a book's account.
     */
    suspend fun add(book: Book): AppResult<Unit>

    suspend fun getLibraryBooks(): AppResult<List<LibraryBook>>
    suspend fun getContinueReading(): AppResult<LibraryBook?>

    /**
     * [getLibraryBooks] and [getContinueReading] as this device already has them, without waiting
     * for the server's copy first. A server that is asleep can take half a minute to answer, so a
     * screen shows these at once and the full answers when they arrive. A repository that never
     * asks a server has nothing to skip, so by default these are the same calls.
     */
    suspend fun getSavedLibraryBooks(): AppResult<List<LibraryBook>> = getLibraryBooks()
    suspend fun getSavedContinueReading(): AppResult<LibraryBook?> = getContinueReading()
    suspend fun updateReadingProgress(bookId: String, progressPercent: Int): AppResult<ReadingProgress>
}
