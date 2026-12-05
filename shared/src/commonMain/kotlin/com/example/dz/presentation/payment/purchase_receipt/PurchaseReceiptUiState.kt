package com.example.dz.presentation.payment.purchase_receipt

import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.PurchasedItem
import com.example.dz.presentation.book.review.formatDate

/** One purchase, as the store charged it. Tax and card details stay with the store's own receipt. */
data class PurchaseReceiptUiState(
    val orderId: String = "",
    /** Set for a book; null for a Premium plan. */
    val bookId: String? = null,
    val title: String = "",
    val author: String = "",
    val coverUrl: String? = null,
    /** Set for a Premium plan: how often it bills. */
    val premiumPeriod: StorePeriod? = null,
    /** Set when this purchase began a free trial: nothing was charged that day. */
    val freeTrial: StorePeriod? = null,
    val price: String = "",
    val dateLabel: String = "",
    val store: StoreName? = null,
    /** The card that paid, when the store said; only the test store does. */
    val paymentLabel: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

fun PurchaseRecord.toPurchaseReceiptUiState(): PurchaseReceiptUiState {
    val base = PurchaseReceiptUiState(
        orderId = orderId,
        price = price,
        dateLabel = formatDate(purchasedAtMillis),
        store = store,
        paymentLabel = paymentLabel,
    )
    return when (val bought = item) {
        is PurchasedItem.Book -> base.copy(
            bookId = bought.bookId, title = bought.title, author = bought.author, coverUrl = bought.coverUrl,
        )
        is PurchasedItem.Premium -> base.copy(premiumPeriod = bought.billingPeriod, freeTrial = bought.freeTrial)
    }
}
