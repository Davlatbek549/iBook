package com.example.dz.presentation.payment.purchase_receipt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.domain.repository.PurchaseRepository
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PurchaseReceiptViewModel(
    private val orderId: String,
    private val purchases: PurchaseRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PurchaseReceiptUiState(orderId = orderId, isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PurchaseReceiptEffect>()
    val effects = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            when (val result = purchases.purchase(orderId)) {
                is AppResult.Success -> _uiState.value = result.data.toPurchaseReceiptUiState()
                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.error.toPresentationMessage())
                }
            }
        }
    }

    fun onEvent(event: PurchaseReceiptEvent) {
        when (event) {
            PurchaseReceiptEvent.BackClicked -> emitEffect(PurchaseReceiptEffect.NavigateBack)
            PurchaseReceiptEvent.ReadNowClicked ->
                _uiState.value.bookId?.let { emitEffect(PurchaseReceiptEffect.NavigateToReading(it)) }
        }
    }

    private fun emitEffect(effect: PurchaseReceiptEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
