package com.example.dz.presentation.payment.payment_failed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PaymentFailedViewModel(reason: StoreFailure, store: StoreName?) : ViewModel() {
    private val _uiState = MutableStateFlow(PaymentFailedUiState(reason, store))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PaymentFailedEffect>()
    val effects = _effects.asSharedFlow()

    fun onEvent(event: PaymentFailedEvent) {
        when (event) {
            PaymentFailedEvent.CloseClicked,
            PaymentFailedEvent.TryAgainClicked -> viewModelScope.launch { _effects.emit(PaymentFailedEffect.NavigateBack) }
        }
    }
}
