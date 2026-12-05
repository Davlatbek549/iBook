package com.example.dz.domain.model

import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StoreProduct

/** A purchase dz has on record for this account: a book to keep, or a Premium plan. */
data class PurchaseRecord(
    /** The store's own order number, which is also how dz refers to the purchase. */
    val orderId: String,
    val productId: String,
    val item: PurchasedItem,
    /** What the store charged, written the way the store wrote it. */
    val price: String,
    val purchasedAtMillis: Long,
    val store: StoreName,
    /** How it was paid, when the store said ("Visa •••• 4242"); null for Apple and Google. */
    val paymentLabel: String? = null,
)

sealed interface PurchasedItem {
    data class Book(
        val bookId: String,
        val title: String,
        val author: String,
        val coverUrl: String?,
    ) : PurchasedItem

    data class Premium(
        val billingPeriod: StorePeriod,
        /** The free start this purchase began with, if it had one. */
        val freeTrial: StorePeriod?,
    ) : PurchasedItem
}

/** The reader's Premium plan, while they have one. */
data class PremiumMembership(
    val productId: String,
    val billingPeriod: StorePeriod,
    val price: String,
    val store: StoreName,
    /** When the free trial ends or the plan next renews: the next day the store charges. */
    val renewsAtMillis: Long,
    val inFreeTrial: Boolean,
)

/** A book as the store would sell it to this reader. */
data class BookOffer(
    val book: Book,
    /** Null when the store does not sell this book. */
    val product: StoreProduct?,
    /** Already bought, so there is nothing to sell. */
    val owned: Boolean,
    /** Which store would take the payment; null when none is connected. */
    val store: StoreName?,
)

/** Whether the store sells a book to this reader, and at what price. */
data class BookSale(
    /** The store's price; null when the store does not sell this book. */
    val price: String?,
    /** Bought already, so there is nothing to sell. */
    val owned: Boolean,
)

/** How a trip to the store's payment sheet ended, once dz has kept whatever came of it. */
sealed interface PurchaseOutcome {
    data class Completed(val record: PurchaseRecord) : PurchaseOutcome

    /** The store took the order but has not been paid yet. */
    data object Pending : PurchaseOutcome

    data object Cancelled : PurchaseOutcome

    data class Failed(val reason: StoreFailure) : PurchaseOutcome
}
