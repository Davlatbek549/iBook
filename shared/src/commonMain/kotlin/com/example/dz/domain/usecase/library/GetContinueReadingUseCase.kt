package com.example.dz.domain.usecase.library

import com.example.dz.domain.repository.LibraryRepository

class GetContinueReadingUseCase(
    private val repository: LibraryRepository
) {
    /** With [waitForServer] false, answers from this device alone; see [LibraryRepository.getSavedContinueReading]. */
    suspend operator fun invoke(waitForServer: Boolean = true) =
        if (waitForServer) repository.getContinueReading() else repository.getSavedContinueReading()
}
