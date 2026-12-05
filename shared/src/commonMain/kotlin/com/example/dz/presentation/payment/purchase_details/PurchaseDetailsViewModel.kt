package com.example.dz.presentation.payment.purchase_details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.model.BookOffer
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.repository.PurchaseRepository
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PurchaseDetailsViewModel(
    private val bookId: String,
    private val purchases: PurchaseRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PurchaseDetailsUiState(bookId = bookId, isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PurchaseDetailsEffect>()
    val effects = _effects.asSharedFlow()

    private var offer: BookOffer? = null

    init {
        load()
    }

    fun onEvent(event: PurchaseDetailsEvent) {
        when (event) {
            PurchaseDetailsEvent.BackClicked -> emitEffect(PurchaseDetailsEffect.NavigateBack)
            PurchaseDetailsEvent.BuyClicked -> buy()
            PurchaseDetailsEvent.ReadClicked -> emitEffect(PurchaseDetailsEffect.NavigateToReading(bookId))
            PurchaseDetailsEvent.PremiumClicked -> emitEffect(PurchaseDetailsEffect.NavigateToPremium)
            PurchaseDetailsEvent.RetryClicked -> load()
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = purchases.bookOffer(bookId)) {
                is AppResult.Success -> {
                    offer = result.data
                    _uiState.update { result.data.toPurchaseDetailsUiState().copy(notice = it.notice) }
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.error.toPresentationMessage())
                }
            }
        }
    }

    private fun buy() {
        val current = offer ?: return
        if (_uiState.value.isPurchasing || !_uiState.value.canBuy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPurchasing = true, notice = null) }
            val outcome = purchases.buyBook(current)
            _uiState.update { it.copy(isPurchasing = false) }
            when (outcome) {
                is PurchaseOutcome.Completed -> {
                    _uiState.update { it.copy(owned = true) }
                    emitEffect(PurchaseDetailsEffect.NavigateToSuccess(outcome.record.orderId))
                }
                PurchaseOutcome.Pending -> _uiState.update { it.copy(notice = PurchaseDetailsNotice.Pending) }
                PurchaseOutcome.Cancelled -> Unit
                is PurchaseOutcome.Failed -> when (outcome.reason) {
                    // Worth another go: the failure screen says what to check first.
                    StoreFailure.PaymentDeclined, StoreFailure.Network, StoreFailure.Unknown ->
                        emitEffect(PurchaseDetailsEffect.NavigateToFailure(outcome.reason))
                    // Trying again would only fail the same way, so say it here.
                    StoreFailure.Unavailable, StoreFailure.NotForSale, StoreFailure.AlreadyOwned ->
                        _uiState.update { it.copy(notice = PurchaseDetailsNotice.Refused(outcome.reason)) }
                }
            }
        }
    }

    private fun emitEffect(effect: PurchaseDetailsEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
