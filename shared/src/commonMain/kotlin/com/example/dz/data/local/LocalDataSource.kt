package com.example.dz.data.local

interface LocalDataSource {
    fun getToken(): String?
    fun getRefreshToken(): String?

    /** Stores a rotated pair from `/auth/refresh`, leaving the signed-in user untouched. */
    fun saveTokens(token: String, refreshToken: String?)
    fun getUserId(): String?
    fun getUserEmail(): String?
    fun getUserName(): String?

    /**
     * The signed-in account's profile photo, or `null`. Kept beside the name so Home, Profile and
     * Settings can show it without asking the server. Set apart from [saveUserSession] because
     * the places that change the name and the places that learn the photo are not the same.
     */
    fun getUserAvatarUrl(): String?
    fun setUserAvatarUrl(url: String?)

    /**
     * The banner and speciality Profile shows under the photo, and the profile visibility
     * Settings shows. Sign-in does not send them, so they come from the profile itself
     * (`/users/me`) and are kept here so those screens open with them rather than filling in a
     * moment later. [getUserSpecialityKind] is a `SpecialityKind` name, `Work` or `Study`;
     * [getUserProfileVisibility] is a `ProfileVisibility` name, `Open` or `Private`.
     */
    fun getUserBannerUrl(): String?
    fun getUserSpeciality(): String?
    fun getUserSpecialityKind(): String?
    fun getUserProfileVisibility(): String?
    fun setUserProfileExtras(bannerUrl: String?, speciality: String?, specialityKind: String?, visibility: String?)

    /** Whether the stored session belongs to an account that has proved its address. */
    fun isEmailVerified(): Boolean

    /** Records that a code was accepted, so a relaunch stops routing back to the code screen. */
    fun setEmailVerified(verified: Boolean)
    fun saveUserSession(
        userId: String,
        name: String,
        email: String,
        token: String,
        refreshToken: String?,
        emailVerified: Boolean
    )
    fun isLoggedIn(): Boolean
    fun clearSession()

    /**
     * Removes everything this device holds for the signed-in account: the session and every
     * per-account setting. Not what belongs to the device itself, such as having seen onboarding.
     */
    fun clearUserData()
    fun getSetting(key: String, default: String = ""): String
    fun saveSetting(key: String, value: String)
    fun removeSetting(key: String)
    fun isOnboardingCompleted(): Boolean
    fun setOnboardingCompleted(completed: Boolean)
}
