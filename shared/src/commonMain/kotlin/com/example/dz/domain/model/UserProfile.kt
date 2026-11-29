package com.example.dz.domain.model

data class UserProfile(
    val user: User,
    val booksRead: Int = 0,
    val friendsCount: Int = 0,
    val collectionsCount: Int = 0,
    val currentGoalMinutes: Int? = null,
    val membershipPlan: MembershipPlan? = null,
    /** From the last profile the server sent; `null` until one has been read on this device. */
    val bannerUrl: String? = null,
    val speciality: String? = null,
    val specialityKind: SpecialityKind? = null,
    val visibility: ProfileVisibility? = null,
)
