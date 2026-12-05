package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.data.billing.PurchaseLedger
import com.example.dz.domain.billing.addTo
import com.example.dz.data.billing.recordedIn
import com.example.dz.domain.billing.DzProducts
import com.example.dz.domain.billing.StoreBilling
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.model.PremiumMembership
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.PurchasedItem
import com.example.dz.domain.repository.MembershipRepository

class MembershipRepositoryImpl(
    private val billing: StoreBilling,
    private val ledger: PurchaseLedger,
    private val now: () -> Long = ::currentEpochMillis,
) : MembershipRepository {

    override val store: StoreName? get() = billing.store

    override suspend fun plans(): AppResult<List<StoreProduct>> =
        when (val result = billing.products(DzProducts.premiumPlans)) {
            is AppResult.Success -> AppResult.Success(
                result.data
                    .filter { it.billingPeriod != null }
                    .sortedBy { DzProducts.premiumPlans.indexOf(it.id) }
            )
            is AppResult.Error -> result
        }

    override suspend fun current(): AppResult<PremiumMembership?> =
        AppResult.Success(ledger.all().firstNotNullOfOrNull { it.toMembership() })

    override suspend fun subscribe(plan: StoreProduct): PurchaseOutcome {
        val store = billing.store ?: return PurchaseOutcome.Failed(StoreFailure.Unavailable)
        val period = plan.billingPeriod ?: return PurchaseOutcome.Failed(StoreFailure.NotForSale)
        return billing.purchase(plan.id).recordedIn(ledger) { receipt ->
            PurchaseRecord(
                orderId = receipt.orderId,
                productId = plan.id,
                item = PurchasedItem.Premium(billingPeriod = period, freeTrial = receipt.freeTrial),
                price = plan.displayPrice,
                purchasedAtMillis = receipt.purchasedAtMillis,
                store = store,
                paymentLabel = receipt.paymentLabel,
            )
        }
    }

    override fun openStoreSettings(productId: String) = billing.openSubscriptionSettings(productId)

    /**
     * The plan as of now. Renewal dates count from the day the trial ended (or the plan began), so
     * a plan started on the 31st renews on the last day of short months and goes back to the 31st.
     */
    private fun PurchaseRecord.toMembership(): PremiumMembership? {
        val plan = item as? PurchasedItem.Premium ?: return null
        val nowMillis = now()
        val trialEnds = plan.freeTrial?.let { it.addTo(purchasedAtMillis) }
        if (trialEnds != null && trialEnds > nowMillis) {
            return PremiumMembership(productId, plan.billingPeriod, price, store, trialEnds, inFreeTrial = true)
        }
        val anchor = trialEnds ?: purchasedAtMillis
        var periods = 1
        while (plan.billingPeriod.times(periods).addTo(anchor) <= nowMillis) periods++
        val renewsAt = plan.billingPeriod.times(periods).addTo(anchor)
        return PremiumMembership(productId, plan.billingPeriod, price, store, renewsAt, inFreeTrial = false)
    }

    private fun StorePeriod.times(n: Int) = StorePeriod(count * n, unit)
}
