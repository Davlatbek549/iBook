package com.example.dz.presentation.payment.payment_success

import com.example.dz.domain.billing.StoreName

data class PaymentSuccessUiState(
    val orderId: String = "",
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val coverUrl: String? = null,
    val price: String = "",
    val store: StoreName? = null,
    val isLoading: Boolean = true,
    /** No book purchase on record under this order number. */
    val isMissing: Boolean = false,
)
