package com.example.dz.presentation.payment.payment_failed

sealed interface PaymentFailedEvent {
    data object CloseClicked : PaymentFailedEvent

    /** Back to the book, where "Buy" opens the store's sheet again. */
    data object TryAgainClicked : PaymentFailedEvent
}
