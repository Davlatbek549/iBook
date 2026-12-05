package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.model.PremiumMembership
import com.example.dz.domain.model.PurchaseOutcome

/** dz Premium: the plans on sale, the reader's own plan, and subscribing through the store. */
interface MembershipRepository {
    /** Which store sells Premium on this phone; null when none is connected yet. */
    val store: StoreName?

    /** The plans the store sells, yearly first. Empty when nothing is on sale. */
    suspend fun plans(): AppResult<List<StoreProduct>>

    /** The reader's plan, or null when they are on the free plan. */
    suspend fun current(): AppResult<PremiumMembership?>

    /** Opens the store's payment sheet for [plan] and keeps the plan if it is paid for. */
    suspend fun subscribe(plan: StoreProduct): PurchaseOutcome

    /** The store's own page for switching or cancelling: dz cannot cancel a plan itself. */
    fun openStoreSettings(productId: String)
}
