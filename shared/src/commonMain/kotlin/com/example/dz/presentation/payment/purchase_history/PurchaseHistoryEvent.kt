package com.example.dz.presentation.payment.purchase_history

sealed interface PurchaseHistoryEvent {
    data object BackClicked : PurchaseHistoryEvent
    data class PurchaseClicked(val orderId: String) : PurchaseHistoryEvent
    data object RetryClicked : PurchaseHistoryEvent
}
