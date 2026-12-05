package com.example.dz.data.billing

import com.example.dz.core.result.AppResult
import com.example.dz.domain.billing.StoreBilling
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.billing.StorePurchaseResult
import com.example.dz.domain.billing.StoreReceipt

/**
 * Release builds until Apple In-App Purchase and Google Play Billing are connected: nothing is on
 * sale, and screens say so instead of offering a button that cannot work.
 */
object UnavailableStoreBilling : StoreBilling {
    override val store: StoreName? = null

    override suspend fun products(ids: List<String>): AppResult<List<StoreProduct>> = AppResult.Success(emptyList())

    override suspend fun purchase(productId: String): StorePurchaseResult =
        StorePurchaseResult.Failed(StoreFailure.Unavailable)

    override suspend fun restore(): AppResult<List<StoreReceipt>> = AppResult.Success(emptyList())

    override fun openSubscriptionSettings(productId: String) = Unit
}
