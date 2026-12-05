package com.example.dz.presentation.payment.purchase_history

import com.example.dz.domain.model.PurchaseRecord

data class PurchaseHistoryUiState(
    /** Newest first. */
    val purchases: List<PurchaseRecord> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)
