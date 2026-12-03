package com.example.dz.data.local

import com.russhwolf.settings.Settings

private object Keys {
    const val TOKEN = "auth_token"
    const val REFRESH_TOKEN = "auth_refresh_token"
    const val USER_ID = "user_id"
    const val USER_EMAIL = "user_email"
    const val USER_NAME = "user_name"
    const val USER_AVATAR_URL = "user_avatar_url"
    const val USER_BANNER_URL = "user_banner_url"
    const val USER_SPECIALITY = "user_speciality"
    const val USER_SPECIALITY_KIND = "user_speciality_kind"
    const val USER_PROFILE_VISIBILITY = "user_profile_visibility"
    const val EMAIL_VERIFIED = "email_verified"
    const val LOGGED_IN = "is_logged_in"
    const val ONBOARDING_COMPLETED = "onboarding_completed"
}

/**
 * Every key written on an account's behalf, by prefix: profile counters, the payment stub, what
 * the old social and notification stubs left behind, the code-send stamps, the reader's places and settings, library sync state, and recent searches.
 * Erasing an account removes these and nothing more — on iOS the store is shared with the system,
 * so clearing it wholesale would take keys that were never the app's. A new per-account key needs one of these prefixes, or a new entry here.
 */
private val USER_DATA_PREFIXES = listOf(
    "profile_",
    "selected_payment_method",
    "purchase_status_",
    // Written by the social and notification stubs before they read from dz-server. Nothing writes
    // them now (the last-known copies of friends, chats and notifications are SocialCache's, keyed
    // per account and erased below), but an install upgraded from then may still hold some, and
    // they are that account's.
    "invited_",
    "unread_",
    "notif_read_",
    "code_sent_at_",
    // Where the reader had got to in each book, which page they pinned, and how they like a page
    // set. All of it is theirs.
    "reader_",
    "reading_sync_",
    "search_",
)

class LocalDataSourceImpl(private val settings: Settings) : LocalDataSource {

    override fun getToken(): String? = settings.getStringOrNull(Keys.TOKEN)

    override fun getRefreshToken(): String? = settings.getStringOrNull(Keys.REFRESH_TOKEN)

    override fun saveTokens(token: String, refreshToken: String?) {
        settings.putString(Keys.TOKEN, token)
        if (refreshToken == null) {
            settings.remove(Keys.REFRESH_TOKEN)
        } else {
            settings.putString(Keys.REFRESH_TOKEN, refreshToken)
        }
    }

    override fun getUserId(): String? = settings.getStringOrNull(Keys.USER_ID)

    override fun getUserEmail(): String? = settings.getStringOrNull(Keys.USER_EMAIL)

    override fun getUserName(): String? = settings.getStringOrNull(Keys.USER_NAME)

    override fun getUserAvatarUrl(): String? = settings.getStringOrNull(Keys.USER_AVATAR_URL)

    override fun setUserAvatarUrl(url: String?) = putOrRemove(Keys.USER_AVATAR_URL, url)

    override fun getUserBannerUrl(): String? = settings.getStringOrNull(Keys.USER_BANNER_URL)

    override fun getUserSpeciality(): String? = settings.getStringOrNull(Keys.USER_SPECIALITY)

    override fun getUserSpecialityKind(): String? = settings.getStringOrNull(Keys.USER_SPECIALITY_KIND)

    override fun getUserProfileVisibility(): String? = settings.getStringOrNull(Keys.USER_PROFILE_VISIBILITY)

    override fun setUserProfileExtras(bannerUrl: String?, speciality: String?, specialityKind: String?, visibility: String?) {
        putOrRemove(Keys.USER_BANNER_URL, bannerUrl)
        putOrRemove(Keys.USER_SPECIALITY, speciality)
        // A kind means nothing without the text it describes.
        putOrRemove(Keys.USER_SPECIALITY_KIND, specialityKind.takeUnless { speciality.isNullOrBlank() })
        putOrRemove(Keys.USER_PROFILE_VISIBILITY, visibility)
    }

    /** Blank is stored as nothing, so a cleared field reads back as `null`, not as "". */
    private fun putOrRemove(key: String, value: String?) {
        if (value.isNullOrBlank()) settings.remove(key) else settings.putString(key, value)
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
        settings.putString(Keys.USER_ID, userId)
        settings.putString(Keys.USER_EMAIL, email)
        settings.putString(Keys.USER_NAME, name)
        settings.putBoolean(Keys.EMAIL_VERIFIED, emailVerified)
        settings.putBoolean(Keys.LOGGED_IN, true)
    }

    override fun isEmailVerified(): Boolean = settings.getBoolean(Keys.EMAIL_VERIFIED, false)

    override fun setEmailVerified(verified: Boolean) {
        settings.putBoolean(Keys.EMAIL_VERIFIED, verified)
    }

    override fun isLoggedIn(): Boolean = settings.getBoolean(Keys.LOGGED_IN, false)

    override fun clearSession() {
        settings.remove(Keys.TOKEN)
        settings.remove(Keys.REFRESH_TOKEN)
        settings.remove(Keys.USER_ID)
        settings.remove(Keys.USER_EMAIL)
        settings.remove(Keys.EMAIL_VERIFIED)
        settings.remove(Keys.USER_NAME)
        settings.remove(Keys.USER_AVATAR_URL)
        settings.remove(Keys.USER_BANNER_URL)
        settings.remove(Keys.USER_SPECIALITY)
        settings.remove(Keys.USER_SPECIALITY_KIND)
        settings.remove(Keys.USER_PROFILE_VISIBILITY)
        settings.putBoolean(Keys.LOGGED_IN, false)
    }

    override fun clearUserData() {
        val owner = getUserId() ?: getSetting("reading_sync_owner")
        clearSession()
        settings.keys
            .filter { key ->
                when {
                    key.startsWith("reading_sync_account_") -> key == "reading_sync_account_$owner"
                    key.startsWith("reader_account_") -> key.startsWith("reader_account_${owner}_")
                    // Last-known friends, chats and notifications: this account's, not another's.
                    key.startsWith(SocialCache.PREFIX) -> key.startsWith("${SocialCache.PREFIX}${owner}_")
                    else -> USER_DATA_PREFIXES.any { key.startsWith(it) }
                }
            }
            .forEach(settings::remove)
    }

    override fun getSetting(key: String, default: String): String =
        settings.getString(key, default)

    override fun saveSetting(key: String, value: String) {
        settings.putString(key, value)
    }

    override fun removeSetting(key: String) {
        settings.remove(key)
    }

    override fun isOnboardingCompleted(): Boolean =
        settings.getBoolean(Keys.ONBOARDING_COMPLETED, false)

    override fun setOnboardingCompleted(completed: Boolean) {
        settings.putBoolean(Keys.ONBOARDING_COMPLETED, completed)
    }
}
