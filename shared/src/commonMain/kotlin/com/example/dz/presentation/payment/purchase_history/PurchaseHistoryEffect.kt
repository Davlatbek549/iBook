package com.example.dz.presentation.payment.purchase_history

sealed interface PurchaseHistoryEffect {
    data object NavigateBack : PurchaseHistoryEffect
    data class NavigateToReceipt(val orderId: String) : PurchaseHistoryEffect
}
