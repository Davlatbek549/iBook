package com.example.dz.data.repository

import com.example.dz.data.local.LocalDataSource
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.HomeCatalogue
import com.example.dz.domain.repository.HomeCatalogueRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Keeps Home's catalogue in the app's settings, as JSON.
 *
 * It is the same for every account: the catalogue is public, and nothing personal goes in it.
 * Descriptions and subject lists are dropped before saving: Home shows neither, a Gutenberg
 * book's subjects alone are most of its size, and these settings are rewritten whole every time
 * any of them changes. A book opened from a saved shelf loads its details afresh anyway.
 */
class LocalHomeCatalogueRepository(
    private val local: LocalDataSource,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : HomeCatalogueRepository {

    override suspend fun saved(): HomeCatalogue? = withContext(io) {
        local.getSetting(KEY).takeIf { it.isNotBlank() }
            // A catalogue saved by an older version that no longer reads is only a slower launch.
            ?.let { runCatching { json.decodeFromString<HomeCatalogue>(it) }.getOrNull() }
            ?.takeIf { it.books.isNotEmpty() || it.shelves.isNotEmpty() }
    }

    override suspend fun save(catalogue: HomeCatalogue) = withContext(io) {
        val slim = catalogue.copy(
            books = catalogue.books.map { it.slim() },
            shelves = catalogue.shelves.map { shelf -> shelf.copy(books = shelf.books.map { it.slim() }) },
        )
        local.saveSetting(KEY, json.encodeToString(slim))
    }

    private fun Book.slim() = copy(description = null, categories = emptyList())

    private companion object {
        const val KEY = "home_catalogue"
        val json = Json { ignoreUnknownKeys = true }
    }
}
