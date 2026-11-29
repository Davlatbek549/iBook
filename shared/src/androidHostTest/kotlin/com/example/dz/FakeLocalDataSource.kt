package com.example.dz

import com.example.dz.data.local.LocalDataSource

/**
 * In-memory [LocalDataSource] shared by the auth tests, so they exercise session storage
 * without touching platform settings.
 */
internal class FakeLocalDataSource : LocalDataSource {
    private val values = mutableMapOf<String, String>()

    override fun getToken(): String? = values["token"]

    override fun getRefreshToken(): String? = values["refreshToken"]

    override fun saveTokens(token: String, refreshToken: String?) {
        values["token"] = token
        if (refreshToken == null) values.remove("refreshToken") else values["refreshToken"] = refreshToken
    }

    override fun getUserId(): String? = values["userId"]
    override fun getUserEmail(): String? = values["email"]
    override fun getUserName(): String? = values["name"]

    override fun getUserAvatarUrl(): String? = values["avatarUrl"]

    override fun setUserAvatarUrl(url: String?) {
        if (url.isNullOrBlank()) values.remove("avatarUrl") else values["avatarUrl"] = url
    }

    override fun getUserBannerUrl(): String? = values["bannerUrl"]
    override fun getUserSpeciality(): String? = values["speciality"]
    override fun getUserSpecialityKind(): String? = values["specialityKind"]
    override fun getUserProfileVisibility(): String? = values["visibility"]

    override fun setUserProfileExtras(bannerUrl: String?, speciality: String?, specialityKind: String?, visibility: String?) {
        fun put(key: String, value: String?) { if (value.isNullOrBlank()) values.remove(key) else values[key] = value }
        put("bannerUrl", bannerUrl)
        put("speciality", speciality)
        put("specialityKind", specialityKind.takeUnless { speciality.isNullOrBlank() })
        put("visibility", visibility)
    }

    override fun saveUserSession(
        userId: String,
        name: String,
        email: String,
        token: String,
        refreshToken: String?,
        emailVerified: Boolean
    ) {
        saveTokens(token, refreshToken)
        values["userId"] = userId
        values["name"] = name
        values["email"] = email
        values["emailVerified"] = emailVerified.toString()
    }

    override fun isEmailVerified(): Boolean = values["emailVerified"].toBoolean()

    override fun setEmailVerified(verified: Boolean) {
        values["emailVerified"] = verified.toString()
    }

    override fun isLoggedIn(): Boolean = !values["token"].isNullOrEmpty()
    override fun clearSession() { values.clear() }

    override fun clearUserData() {
        val onboarded = values["onboardingCompleted"]
        values.clear()
        onboarded?.let { values["onboardingCompleted"] = it }
    }
    override fun getSetting(key: String, default: String): String = values[key] ?: default
    override fun saveSetting(key: String, value: String) { values[key] = value }
    override fun removeSetting(key: String) { values.remove(key) }

    override fun isOnboardingCompleted(): Boolean = values["onboardingCompleted"].toBoolean()

    override fun setOnboardingCompleted(completed: Boolean) {
        values["onboardingCompleted"] = completed.toString()
    }
}
