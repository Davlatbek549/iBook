package com.example.dz.domain.usecase.book

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.HomeCatalogue
import com.example.dz.domain.repository.BookRepository
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Asks for Home's catalogue ahead of Home: Picked for you and the first genre shelves.
 *
 * The splash starts this and does not wait for it, so the app opens exactly as fast as before.
 * The repository shares a request already on its way, so when Home asks it joins these instead
 * of starting from nothing. Picked for you usually answers before the splash has finished;
 * the genre shelves, which take seconds, land that much sooner.
 *
 * The catalogue is public and the same for everyone, so it is worth asking even before anyone has
 * signed in: a new reader's Home is ready by the time onboarding and sign-in are done.
 */
class WarmUpHomeCatalogueUseCase(
    private val repository: BookRepository,
) {
    suspend operator fun invoke() = coroutineScope {
        launch { repository.getHomeBooks() }
        val categories = (repository.getCategories() as? AppResult.Success)?.data.orEmpty()
        categories.take(HomeCatalogue.SHELF_COUNT).forEach { category ->
            launch { repository.getBooksByCategory(category.id) }
        }
    }
}
