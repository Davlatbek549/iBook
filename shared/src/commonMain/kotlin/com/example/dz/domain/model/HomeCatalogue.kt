package com.example.dz.domain.model

import kotlinx.serialization.Serializable

/**
 * The catalogue half of Home, as it was last shown: Picked for you and the genre shelves.
 *
 * Kept on the device so a launch can show it straight away while the catalogues are asked again;
 * they are free public services and can take tens of seconds to answer, or not answer at all.
 */
@Serializable
data class HomeCatalogue(
    /** Picked for you, Editor's pick and New this week, in the order the catalogue gave them. */
    val books: List<Book> = emptyList(),
    /** The genre shelves, in the order Home shows them. */
    val shelves: List<HomeCatalogueShelf> = emptyList(),
) {
    companion object {
        /**
         * Genre carousels on Home: enough to browse, few enough that Home still opens quickly.
         * Each is its own slow request; the genre tiles below carry the rest.
         */
        const val SHELF_COUNT = 3
    }
}

@Serializable
data class HomeCatalogueShelf(
    val category: Category,
    val books: List<Book>,
)
