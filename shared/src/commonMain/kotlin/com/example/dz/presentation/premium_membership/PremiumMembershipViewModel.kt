package com.example.dz.presentation.premium_membership

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.addTo
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.repository.MembershipRepository
import com.example.dz.domain.repository.PurchaseRepository
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class PremiumMembershipViewModel(
    private val membership: MembershipRepository,
    private val purchases: PurchaseRepository,
    private val now: () -> Long = ::currentEpochMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PremiumMembershipUiState(store = membership.store))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PremiumMembershipEffect>()
    val effects = _effects.asSharedFlow()

    init {
        load(quietly = false)
    }

    fun onEvent(event: PremiumMembershipEvent) {
        val state = _uiState.value
        when (event) {
            PremiumMembershipEvent.BackClicked -> emitEffect(PremiumMembershipEffect.NavigateBack)
            is PremiumMembershipEvent.PlanSelected -> if (!state.isPurchasing) {
                _uiState.update { it.copy(selectedPlanId = event.planId) }
            }
            PremiumMembershipEvent.SubscribeClicked -> state.selectedPlan?.let { subscribe(it.product) }
            PremiumMembershipEvent.SwitchPlanClicked -> state.otherPlan?.let { subscribe(it.product) }
            PremiumMembershipEvent.ManageClicked -> state.membership?.let { membership.openStoreSettings(it.productId) }
            PremiumMembershipEvent.BillingHistoryClicked -> emitEffect(PremiumMembershipEffect.NavigateToBillingHistory)
            PremiumMembershipEvent.RestoreClicked -> restore()
            PremiumMembershipEvent.RetryClicked -> load(quietly = false)
            PremiumMembershipEvent.Resumed -> if (!state.isLoading && !state.isPurchasing) load(quietly = true)
        }
    }

    /** [quietly] keeps what is on screen while it refreshes, rather than flashing a spinner. */
    private fun load(quietly: Boolean) {
        viewModelScope.launch {
            if (!quietly) _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val plans = membership.plans()
            val current = membership.current()
            _uiState.update { state ->
                when {
                    plans is AppResult.Error -> state.copy(isLoading = false, errorMessage = plans.error.toPresentationMessage())
                    current is AppResult.Error -> state.copy(isLoading = false, errorMessage = current.error.toPresentationMessage())
                    else -> {
                        val offered = (plans as AppResult.Success).data.toPlanUi(now())
                        state.copy(
                            isLoading = false,
                            errorMessage = null,
                            store = membership.store,
                            membership = (current as AppResult.Success).data,
                            plans = offered,
                            selectedPlanId = state.selectedPlanId?.takeIf { id -> offered.any { it.id == id } }
                                ?: offered.firstOrNull()?.id,
                        )
                    }
                }
            }
        }
    }

    private fun subscribe(plan: StoreProduct) {
        if (_uiState.value.isPurchasing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPurchasing = true, notice = null) }
            val notice = when (val outcome = membership.subscribe(plan)) {
                is PurchaseOutcome.Completed -> PremiumNotice.Welcome
                PurchaseOutcome.Pending -> PremiumNotice.Pending
                PurchaseOutcome.Cancelled -> null
                is PurchaseOutcome.Failed -> PremiumNotice.Failed(outcome.reason)
            }
            _uiState.update { it.copy(isPurchasing = false, notice = notice) }
            // A purchase changes the plan, and can use up the free trial the price list still offers.
            if (notice == PremiumNotice.Welcome) load(quietly = true)
        }
    }

    private fun restore() {
        if (_uiState.value.isRestoring || _uiState.value.isPurchasing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRestoring = true, notice = null) }
            val notice = when (val result = purchases.restore()) {
                is AppResult.Success -> PremiumNotice.Restored(result.data)
                is AppResult.Error -> PremiumNotice.Failed(
                    if (result.error == AppError.Network || result.error == AppError.Timeout) StoreFailure.Network
                    else StoreFailure.Unknown
                )
            }
            val current = (membership.current() as? AppResult.Success)?.data
            _uiState.update { it.copy(isRestoring = false, notice = notice, membership = current ?: it.membership) }
        }
    }

    private fun emitEffect(effect: PremiumMembershipEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}

/**
 * Each plan's saving against the shortest one, per month: the yearly plan at $69 against $7.99 a
 * month saves 28%. A plan that saves nothing shows nothing rather than "Save 0%". A free trial
 * started at [nowMillis] would end when [PremiumPlanUi.trialEndsAtMillis] says.
 */
internal fun List<StoreProduct>.toPlanUi(nowMillis: Long): List<PremiumPlanUi> {
    fun perMonth(product: StoreProduct): Double? {
        val period = product.billingPeriod ?: return null
        val months = when (period.unit) {
            StorePeriod.PeriodUnit.Month -> period.count.toDouble()
            StorePeriod.PeriodUnit.Year -> period.count * 12.0
            StorePeriod.PeriodUnit.Week -> period.count * 7 / 30.0
            StorePeriod.PeriodUnit.Day -> period.count / 30.0
        }
        return product.priceMicros / months
    }
    val baseline = minByOrNull { it.billingPeriod?.approximateDays ?: Int.MAX_VALUE }?.let(::perMonth)
    return map { product ->
        val saving = if (baseline == null || baseline <= 0.0) null else perMonth(product)?.let { (1 - it / baseline) * 100 }
        PremiumPlanUi(
            product = product,
            savingsPercent = saving?.roundToInt()?.takeIf { it > 0 },
            trialEndsAtMillis = product.freeTrial?.addTo(nowMillis),
        )
    }
}
