package com.example.dz.presentation.payment.payment_success

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.PurchasedItem
import com.example.dz.domain.repository.PurchaseRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "It's yours", read back from the purchase on record rather than carried over from the last screen. */
class PaymentSuccessViewModel(
    private val orderId: String,
    private val purchases: PurchaseRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PaymentSuccessUiState(orderId = orderId))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PaymentSuccessEffect>()
    val effects = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            val record = (purchases.purchase(orderId) as? AppResult.Success)?.data
            val book = record?.item as? PurchasedItem.Book
            _uiState.update {
                if (record == null || book == null) {
                    it.copy(isLoading = false, isMissing = true)
                } else {
                    it.copy(
                        bookId = book.bookId,
                        title = book.title,
                        author = book.author,
                        coverUrl = book.coverUrl,
                        price = record.price,
                        store = record.store,
                        isLoading = false,
                        isMissing = false,
                    )
                }
            }
        }
    }

    fun onEvent(event: PaymentSuccessEvent) {
        val state = _uiState.value
        when (event) {
            PaymentSuccessEvent.CloseClicked -> emitEffect(PaymentSuccessEffect.NavigateToHome)
            PaymentSuccessEvent.StartReadingClicked -> if (state.bookId.isNotBlank()) {
                emitEffect(PaymentSuccessEffect.NavigateToReading(state.bookId))
            }
            PaymentSuccessEvent.ViewReceiptClicked -> if (!state.isMissing && !state.isLoading) {
                emitEffect(PaymentSuccessEffect.NavigateToReceipt(state.orderId))
            }
        }
    }

    private fun emitEffect(effect: PaymentSuccessEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}
