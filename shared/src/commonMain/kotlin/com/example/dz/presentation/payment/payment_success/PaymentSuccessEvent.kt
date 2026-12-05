package com.example.dz.presentation.payment.payment_success

sealed interface PaymentSuccessEvent {
    data object CloseClicked : PaymentSuccessEvent
    data object ViewReceiptClicked : PaymentSuccessEvent
    data object StartReadingClicked : PaymentSuccessEvent
}
