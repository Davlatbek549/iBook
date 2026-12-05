package com.example.dz.presentation.payment.purchase_details

import com.example.dz.domain.billing.StoreFailure

sealed interface PurchaseDetailsEffect {
    data object NavigateBack : PurchaseDetailsEffect
    data class NavigateToSuccess(val orderId: String) : PurchaseDetailsEffect
    data class NavigateToFailure(val reason: StoreFailure) : PurchaseDetailsEffect
    data class NavigateToReading(val bookId: String) : PurchaseDetailsEffect
    data object NavigateToPremium : PurchaseDetailsEffect
}
