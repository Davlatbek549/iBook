package com.example.dz.presentation.payment.purchase_history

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

class PurchaseHistoryViewModel(private val purchases: PurchaseRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(PurchaseHistoryUiState())
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PurchaseHistoryEffect>()
    val effects = _effects.asSharedFlow()

    init {
        load()
    }

    fun onEvent(event: PurchaseHistoryEvent) {
        when (event) {
            PurchaseHistoryEvent.BackClicked -> emitEffect(PurchaseHistoryEffect.NavigateBack)
            is PurchaseHistoryEvent.PurchaseClicked -> emitEffect(PurchaseHistoryEffect.NavigateToReceipt(event.orderId))
            PurchaseHistoryEvent.RetryClicked -> load()
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = purchases.history()) {
                is AppResult.Success -> _uiState.update { it.copy(purchases = result.data, isLoading = false) }
                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.error.toPresentationMessage())
                }
            }
        }
    }

    private fun emitEffect(effect: PurchaseHistoryEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
