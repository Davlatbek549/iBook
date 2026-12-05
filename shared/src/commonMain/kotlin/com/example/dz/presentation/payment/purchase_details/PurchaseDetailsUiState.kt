package com.example.dz.presentation.payment.purchase_details

import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.model.BookOffer

/** Buying one book to keep. The store shows its own payment sheet; this screen only says what and how much. */
data class PurchaseDetailsUiState(
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val coverUrl: String? = null,
    /** The store's price for this reader; null when the store does not sell this book. */
    val price: String? = null,
    val store: StoreName? = null,
    val owned: Boolean = false,
    val isLoading: Boolean = false,
    /** The store's payment sheet is open, or its answer is being kept. */
    val isPurchasing: Boolean = false,
    val errorMessage: String? = null,
    val notice: PurchaseDetailsNotice? = null,
) {
    val canBuy: Boolean get() = store != null && price != null && !owned
}

sealed interface PurchaseDetailsNotice {
    /** The store took the order but is waiting, e.g. for a parent's approval. */
    data object Pending : PurchaseDetailsNotice

    /** A refusal said on this screen rather than on the failure screen: nothing to retry. */
    data class Refused(val reason: StoreFailure) : PurchaseDetailsNotice
}

fun BookOffer.toPurchaseDetailsUiState(): PurchaseDetailsUiState =
    PurchaseDetailsUiState(
        bookId = book.id,
        title = book.title,
        author = book.authors.firstOrNull()?.name.orEmpty(),
        coverUrl = book.coverUrl,
        price = product?.displayPrice,
        store = store,
        owned = owned,
    )
