package com.example.dz.data.billing

import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.domain.billing.DzProducts
import com.example.dz.domain.billing.StoreBilling
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.billing.StorePurchaseResult
import com.example.dz.domain.billing.StoreReceipt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A stand-in for the app store in debug builds, until the Apple and Google developer accounts exist.
 *
 * It sells both Premium plans and the few books in [FAKE_BOOKS] at test prices. Where Apple or
 * Google would show their payment sheet, it shows the designed checkout (`FakeCheckoutHost`):
 * confirm order, payment methods and card details, paid with test cards from [FakeWallet]. The card
 * decides how the payment ends, so the paid, declined, waiting and cancelled paths can all be tried.
 * It never touches money, and what it "owns" lasts only until the app is closed.
 */
class FakeStoreBilling(private val now: () -> Long = ::currentEpochMillis) : StoreBilling {
    override val store: StoreName = StoreName.Fake

    private val _request = MutableStateFlow<FakeStoreRequest?>(null)

    /** What the fake store is showing right now, if anything. */
    val request: StateFlow<FakeStoreRequest?> = _request.asStateFlow()

    private val owned = mutableListOf<StoreReceipt>()
    private var orders = 0
    private var trialUsed = false

    override suspend fun products(ids: List<String>): AppResult<List<StoreProduct>> =
        AppResult.Success(ids.mapNotNull(::productFor))

    override suspend fun purchase(productId: String): StorePurchaseResult {
        val product = productFor(productId) ?: return StorePurchaseResult.Failed(StoreFailure.NotForSale)
        if (owned.any { it.productId == productId }) return StorePurchaseResult.Failed(StoreFailure.AlreadyOwned)

        val answer = CompletableDeferred<FakeStoreResult>()
        _request.value = FakeStoreRequest.Payment(product, answer)
        val (chosen, paidWith) = try {
            answer.await()
        } finally {
            _request.value = null
        }
        return when (chosen) {
            FakeStoreAnswer.Pay -> StorePurchaseResult.Purchased(complete(product, paidWith))
            FakeStoreAnswer.Decline -> StorePurchaseResult.Failed(StoreFailure.PaymentDeclined)
            FakeStoreAnswer.Wait -> StorePurchaseResult.Pending
            FakeStoreAnswer.Cancel -> StorePurchaseResult.Cancelled
        }
    }

    override suspend fun restore(): AppResult<List<StoreReceipt>> = AppResult.Success(owned.toList())

    override fun openSubscriptionSettings(productId: String) {
        _request.value = FakeStoreRequest.SubscriptionSettings(productId)
    }

    /** Closes whatever the fake store is showing. A payment closed this way counts as cancelled. */
    fun dismiss() {
        when (val shown = _request.value) {
            is FakeStoreRequest.Payment -> shown.answer(FakeStoreAnswer.Cancel)
            is FakeStoreRequest.SubscriptionSettings -> _request.value = null
            null -> Unit
        }
    }

    private fun complete(product: StoreProduct, paidWith: String?): StoreReceipt {
        orders += 1
        if (product.freeTrial != null) trialUsed = true
        // Switching plans replaces the other one, as both real stores do.
        if (DzProducts.isPremium(product.id)) owned.removeAll { DzProducts.isPremium(it.productId) }
        val receipt = StoreReceipt(
            orderId = "TEST-${now()}-$orders",
            productId = product.id,
            purchasedAtMillis = now(),
            verificationToken = "fake-token-$orders",
            freeTrial = product.freeTrial,
            paymentLabel = paidWith,
        )
        owned += receipt
        return receipt
    }

    private fun productFor(id: String): StoreProduct? {
        val trial = StorePeriod(1, StorePeriod.PeriodUnit.Month).takeUnless { trialUsed }
        return when {
            id == DzProducts.PREMIUM_MONTHLY -> StoreProduct(
                id, "$7.99", 7_990_000, StorePeriod(1, StorePeriod.PeriodUnit.Month), trial, title = "dz Premium (Monthly)",
            )
            id == DzProducts.PREMIUM_YEARLY -> StoreProduct(
                id, "$69.00", 69_000_000, StorePeriod(1, StorePeriod.PeriodUnit.Year), trial, title = "dz Premium (Yearly)",
            )
            else -> bookFor(id)?.let { StoreProduct(id, it.displayPrice, it.priceMicros, title = it.title) }
        }
    }

    companion object {
        /**
         * What the test store sells besides Premium: a few well-known books, so buying one can be
         * tried from the book page. Every other book stays free to read, as it is today.
         */
        val FAKE_BOOKS = listOf(
            FakeBook("gutenberg-1342", "Pride and Prejudice", "Jane Austen", "$4.99", 4_990_000),
            FakeBook("gutenberg-84", "Frankenstein", "Mary Shelley", "$4.99", 4_990_000),
            FakeBook("gutenberg-11", "Alice's Adventures in Wonderland", "Lewis Carroll", "$3.99", 3_990_000),
        )

        /** The test book a store product stands for, if it is one. */
        fun bookFor(productId: String): FakeBook? = FAKE_BOOKS.firstOrNull { DzProducts.book(it.bookId) == productId }
    }
}

data class FakeBook(
    val bookId: String,
    val title: String,
    val author: String,
    val displayPrice: String,
    val priceMicros: Long,
)

sealed interface FakeStoreRequest {
    class Payment(
        val product: StoreProduct,
        private val answer: CompletableDeferred<FakeStoreResult>,
    ) : FakeStoreRequest {
        /** Ends the payment; [paidWith] is the card's label, kept on the receipt when it pays. */
        fun answer(chosen: FakeStoreAnswer, paidWith: String? = null) {
            answer.complete(FakeStoreResult(chosen, paidWith))
        }
    }

    /** Where a release build opens the store's own subscription page. */
    data class SubscriptionSettings(val productId: String) : FakeStoreRequest
}

enum class FakeStoreAnswer { Pay, Decline, Wait, Cancel }

data class FakeStoreResult(val answer: FakeStoreAnswer, val paidWith: String? = null)
