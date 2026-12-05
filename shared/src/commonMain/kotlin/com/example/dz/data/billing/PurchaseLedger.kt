package com.example.dz.data.billing

import com.example.dz.data.local.LocalDataSource
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StorePurchaseResult
import com.example.dz.domain.billing.StoreReceipt
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.PurchasedItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Purchases kept on this phone, per account.
 *
 * This stands in until dz-server keeps them: the server will check each receipt with Apple or
 * Google before granting anything, and will hear about renewals, cancellations and refunds from
 * the stores. This phone cannot do either, so a plan here is assumed to keep renewing.
 */
class PurchaseLedger(private val local: LocalDataSource) {

    /** This account's purchases, newest first. Empty when nobody is signed in. */
    fun all(): List<PurchaseRecord> {
        val key = key() ?: return emptyList()
        val stored = local.getSetting(key).takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching { json.decodeFromString<List<StoredPurchase>>(stored) }
            .getOrDefault(emptyList())
            .mapNotNull { it.toRecord() }
            // Stored oldest first; reversed so that of two purchases in the same instant, the
            // later one still comes first (the sort is stable).
            .asReversed()
            .sortedByDescending { it.purchasedAtMillis }
    }

    /** Keeps [record], replacing any earlier copy of the same order. Ignored when signed out. */
    fun add(record: PurchaseRecord) {
        val key = key() ?: return
        val kept = all().filterNot { it.orderId == record.orderId } + record
        local.saveSetting(key, json.encodeToString(kept.map { it.toStored() }))
    }

    private fun key(): String? = local.getUserId()?.takeIf { it.isNotBlank() }?.let { "purchases_$it" }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Keeps a paid purchase in [ledger]; every other ending passes straight through. */
internal inline fun StorePurchaseResult.recordedIn(
    ledger: PurchaseLedger,
    toRecord: (StoreReceipt) -> PurchaseRecord,
): PurchaseOutcome = when (this) {
    is StorePurchaseResult.Purchased -> PurchaseOutcome.Completed(toRecord(receipt).also(ledger::add))
    StorePurchaseResult.Pending -> PurchaseOutcome.Pending
    StorePurchaseResult.Cancelled -> PurchaseOutcome.Cancelled
    is StorePurchaseResult.Failed -> PurchaseOutcome.Failed(reason)
}

@Serializable
private data class StoredPurchase(
    val orderId: String,
    val productId: String,
    val price: String,
    val purchasedAtMillis: Long,
    val store: String,
    val bookId: String? = null,
    val title: String? = null,
    val author: String? = null,
    val coverUrl: String? = null,
    val periodCount: Int? = null,
    val periodUnit: String? = null,
    val trialCount: Int? = null,
    val trialUnit: String? = null,
    val paymentLabel: String? = null,
)

private fun PurchaseRecord.toStored(): StoredPurchase {
    val base = StoredPurchase(orderId, productId, price, purchasedAtMillis, store.name, paymentLabel = paymentLabel)
    return when (val bought = item) {
        is PurchasedItem.Book -> base.copy(
            bookId = bought.bookId, title = bought.title, author = bought.author, coverUrl = bought.coverUrl,
        )
        is PurchasedItem.Premium -> base.copy(
            periodCount = bought.billingPeriod.count, periodUnit = bought.billingPeriod.unit.name,
            trialCount = bought.freeTrial?.count, trialUnit = bought.freeTrial?.unit?.name,
        )
    }
}

private fun StoredPurchase.toRecord(): PurchaseRecord? {
    val storeName = StoreName.entries.firstOrNull { it.name == store } ?: return null
    val item = when {
        bookId != null -> PurchasedItem.Book(bookId, title.orEmpty(), author.orEmpty(), coverUrl)
        periodCount != null -> PurchasedItem.Premium(
            billingPeriod = period(periodCount, periodUnit) ?: return null,
            freeTrial = trialCount?.let { period(it, trialUnit) },
        )
        else -> return null
    }
    return PurchaseRecord(orderId, productId, item, price, purchasedAtMillis, storeName, paymentLabel)
}

private fun period(count: Int, unit: String?): StorePeriod? =
    StorePeriod.PeriodUnit.entries.firstOrNull { it.name == unit }?.let { StorePeriod(count, it) }
