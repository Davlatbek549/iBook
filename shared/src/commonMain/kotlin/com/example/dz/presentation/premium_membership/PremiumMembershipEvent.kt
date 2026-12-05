package com.example.dz.presentation.premium_membership

sealed interface PremiumMembershipEvent {
    data object BackClicked : PremiumMembershipEvent
    data class PlanSelected(val planId: String) : PremiumMembershipEvent

    /** Buy the selected plan through the store. */
    data object SubscribeClicked : PremiumMembershipEvent

    /** A member moving to the other plan, also through the store. */
    data object SwitchPlanClicked : PremiumMembershipEvent

    /** Opens the store's own subscription page, where a plan is changed or cancelled. */
    data object ManageClicked : PremiumMembershipEvent
    data object BillingHistoryClicked : PremiumMembershipEvent
    data object RestoreClicked : PremiumMembershipEvent
    data object RetryClicked : PremiumMembershipEvent

    /** Back on screen, e.g. from the store's subscription page; the plan may have changed. */
    data object Resumed : PremiumMembershipEvent
}
