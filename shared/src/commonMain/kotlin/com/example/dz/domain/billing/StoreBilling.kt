package com.example.dz.domain.billing

import com.example.dz.core.result.AppResult

/**
 * The phone's app store, which takes every payment in dz.
 *
 * Apple and Google require anything read or used inside the app to be bought through their own
 * billing, so dz never sees a card: the store shows its own payment sheet, charges the card the
 * reader already keeps with it, and hands back a receipt.
 *
 * Release builds have no store yet (`UnavailableStoreBilling`) until the developer accounts and
 * products exist. Debug builds use `FakeStoreBilling`, which asks on screen how each payment ends.
 */
interface StoreBilling {
    /** Which store takes the money, so screens can say so. Null when no store is connected. */
    val store: StoreName?

    /**
     * The products this store sells, with the prices it will charge this reader. Ids it does not
     * sell are left out rather than failing the whole call.
     */
    suspend fun products(ids: List<String>): AppResult<List<StoreProduct>>

    /** Shows the store's payment sheet and waits for the reader to finish with it. */
    suspend fun purchase(productId: String): StorePurchaseResult

    /** Everything this store account has bought and still owns, for "Restore purchases". */
    suspend fun restore(): AppResult<List<StoreReceipt>>

    /**
     * Opens the store's own page for changing or cancelling a subscription. dz cannot cancel one
     * itself: the store holds it.
     */
    fun openSubscriptionSettings(productId: String)
}

enum class StoreName { AppStore, GooglePlay, Fake }

data class StoreProduct(
    val id: String,
    /** The price as the store writes it for this reader, currency included. */
    val displayPrice: String,
    /** The same price in millionths of the currency unit, for comparing plans. Never shown. */
    val priceMicros: Long,
    /** How often a subscription bills. Null for a book, which is paid for once. */
    val billingPeriod: StorePeriod? = null,
    /** A free start the store will give this reader. Null when there is none, or it was used. */
    val freeTrial: StorePeriod? = null,
    /** The product's name as the store lists it, e.g. a book's title. */
    val title: String = "",
)

data class StorePeriod(val count: Int, val unit: PeriodUnit) {
    enum class PeriodUnit { Day, Week, Month, Year }

    /** Roughly how many days this lasts, for working out dates. Months count as 30 days. */
    val approximateDays: Int
        get() = count * when (unit) {
            PeriodUnit.Day -> 1
            PeriodUnit.Week -> 7
            PeriodUnit.Month -> 30
            PeriodUnit.Year -> 365
        }
}

sealed interface StorePurchaseResult {
    data class Purchased(val receipt: StoreReceipt) : StorePurchaseResult

    /** The store has the order but no money yet, e.g. it is waiting for a parent to approve it. */
    data object Pending : StorePurchaseResult

    /** The reader closed the store's sheet. Nothing was charged. */
    data object Cancelled : StorePurchaseResult

    data class Failed(val reason: StoreFailure) : StorePurchaseResult
}

enum class StoreFailure {
    /** No store on this build or device. */
    Unavailable,

    /** The store does not sell this product. */
    NotForSale,

    /** The store refused the card. */
    PaymentDeclined,

    /** This store account owns it already. */
    AlreadyOwned,

    Network,
    Unknown,
}

data class StoreReceipt(
    /** The store's own order number: Apple's transaction id, Google's order id. */
    val orderId: String,
    val productId: String,
    val purchasedAtMillis: Long,
    /** What dz-server will send to Apple or Google to check that the purchase is real. */
    val verificationToken: String,
    /**
     * The free start the store actually gave with this purchase. Taken from the store's answer,
     * not from the price list shown earlier, which may be out of date by the time the reader pays.
     */
    val freeTrial: StorePeriod? = null,
    /**
     * How it was paid, when the store says: "Visa •••• 4242". Apple and Google keep that to
     * themselves, so only the test store fills it in.
     */
    val paymentLabel: String? = null,
)

/** Product ids, exactly as they are to be set up in App Store Connect and Play Console. */
object DzProducts {
    const val PREMIUM_MONTHLY = "dz.premium.monthly"
    const val PREMIUM_YEARLY = "dz.premium.yearly"

    /** Yearly first: it is the one the Premium screen picks for you. */
    val premiumPlans = listOf(PREMIUM_YEARLY, PREMIUM_MONTHLY)

    private const val BOOK_PREFIX = "dz.book."

    fun isPremium(productId: String): Boolean = productId in premiumPlans

    fun isBook(productId: String): Boolean = productId.startsWith(BOOK_PREFIX)

    /**
     * One product per book, bought once and kept. Both stores allow only lowercase letters,
     * digits, dots and underscores, so anything else in the book id becomes an underscore.
     */
    fun book(bookId: String): String =
        BOOK_PREFIX + bookId.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }.joinToString("")
}
