package com.example.dz.domain.usecase.user

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.MembershipPlan
import com.example.dz.domain.model.UserProfile
import com.example.dz.domain.repository.MembershipRepository
import com.example.dz.domain.repository.UserRepository

class GetProfileUseCase(
    private val repository: UserRepository,
    /** Fills in the reader's Premium plan. Without it, the profile reads as the free plan. */
    private val membership: MembershipRepository? = null,
) {
    suspend operator fun invoke(): AppResult<UserProfile> {
        val result = repository.getProfile()
        if (result !is AppResult.Success || membership == null) return result
        val plan = (membership.current() as? AppResult.Success)?.data ?: return result
        return AppResult.Success(
            result.data.copy(
                membershipPlan = MembershipPlan(
                    id = plan.productId,
                    title = PREMIUM_TITLE,
                    price = plan.price,
                    benefits = emptyList(),
                    isCurrentPlan = true,
                )
            )
        )
    }

    private companion object {
        /** Beside the "Free plan" the Profile and Settings rows already say in code. */
        const val PREMIUM_TITLE = "dz Premium"
    }
}
