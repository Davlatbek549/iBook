package com.example.dz.presentation.premium_membership

import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.model.PremiumMembership

/**
 * One screen, two faces: on the free plan it offers Premium; once the reader has a plan it shows
 * that plan, what it costs, and where the store lets them change or cancel it.
 */
data class PremiumMembershipUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    /** Who takes the payment. Null when no store is connected, and then nothing is on sale. */
    val store: StoreName? = null,
    /** Null on the free plan. */
    val membership: PremiumMembership? = null,
    /** The plans the store sells, yearly first. */
    val plans: List<PremiumPlanUi> = emptyList(),
    val selectedPlanId: String? = null,
    /** The store's payment sheet is open, or its answer is being kept. */
    val isPurchasing: Boolean = false,
    val isRestoring: Boolean = false,
    val notice: PremiumNotice? = null,
) {
    val selectedPlan: PremiumPlanUi? get() = plans.firstOrNull { it.id == selectedPlanId }

    /** The plan a member could switch to, if the store sells another. */
    val otherPlan: PremiumPlanUi? get() = membership?.let { current -> plans.firstOrNull { it.id != current.productId } }

    /** False in builds with no store, where the screen says Premium is not on sale yet. */
    val canBuy: Boolean get() = store != null && plans.isNotEmpty()
}

data class PremiumPlanUi(
    val product: StoreProduct,
    /** How much less it costs per month than the shortest plan; null unless it is cheaper. */
    val savingsPercent: Int? = null,
    /** When a free trial started now would end, i.e. the first day the store charges. */
    val trialEndsAtMillis: Long? = null,
) {
    val id: String get() = product.id
}

sealed interface PremiumNotice {
    /** The store took the payment; the plan is on. */
    data object Welcome : PremiumNotice

    /** The store has the order but is waiting, e.g. for a parent's approval. */
    data object Pending : PremiumNotice

    data class Failed(val reason: StoreFailure) : PremiumNotice

    /** How many purchases "Restore purchases" brought back; 0 means there was nothing to restore. */
    data class Restored(val count: Int) : PremiumNotice
}
