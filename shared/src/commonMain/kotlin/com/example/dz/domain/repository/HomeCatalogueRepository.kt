package com.example.dz.domain.repository

import com.example.dz.domain.model.HomeCatalogue

/** What Home last showed from the catalogue, kept on this device; see [HomeCatalogue]. */
interface HomeCatalogueRepository {
    /** The catalogue as last saved, or null before the first one has loaded on this device. */
    suspend fun saved(): HomeCatalogue?

    suspend fun save(catalogue: HomeCatalogue)
}
