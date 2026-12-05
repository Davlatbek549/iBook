package com.example.dz.presentation.payment.payment_failed

import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName

data class PaymentFailedUiState(
    val reason: StoreFailure = StoreFailure.Unknown,
    val store: StoreName? = null,
)
