package com.example.dz.domain.usecase.library

import com.example.dz.domain.repository.LibraryRepository

class GetLibraryBooksUseCase(
    private val repository: LibraryRepository
) {
    /** With [waitForServer] false, answers from this device alone; see [LibraryRepository.getSavedLibraryBooks]. */
    suspend operator fun invoke(waitForServer: Boolean = true) =
        if (waitForServer) repository.getLibraryBooks() else repository.getSavedLibraryBooks()
}
