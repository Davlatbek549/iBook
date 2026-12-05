package com.example.dz.presentation.payment.purchase_details

sealed interface PurchaseDetailsEvent {
    data object BackClicked : PurchaseDetailsEvent
    data object BuyClicked : PurchaseDetailsEvent

    /** Already owned: open it instead. */
    data object ReadClicked : PurchaseDetailsEvent

    /** The other way in: Premium opens every book. */
    data object PremiumClicked : PurchaseDetailsEvent
    data object RetryClicked : PurchaseDetailsEvent
}
