package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.model.BookOffer
import com.example.dz.domain.model.BookSale
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.model.PurchaseRecord

/** Books bought to keep, and the record of everything this account has paid for. */
interface PurchaseRepository {
    /** Which store takes payments on this phone; null when none is connected yet. */
    val store: StoreName?

    /** The book, its price at the store, and whether this reader already owns it. */
    suspend fun bookOffer(bookId: String): AppResult<BookOffer>

    /** Whether the store sells [bookId] and this reader owns it, without loading the book itself. */
    suspend fun bookSale(bookId: String): AppResult<BookSale>

    /** Opens the store's payment sheet for the book and keeps it if it is paid for. */
    suspend fun buyBook(offer: BookOffer): PurchaseOutcome

    /** Everything this account has bought, newest first. */
    suspend fun history(): AppResult<List<PurchaseRecord>>

    suspend fun purchase(orderId: String): AppResult<PurchaseRecord>

    /**
     * Asks the store for what this store account owns and keeps anything dz had lost track of.
     * Returns how many purchases came back.
     */
    suspend fun restore(): AppResult<Int>
}
