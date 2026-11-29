package com.example.dz.presentation.settings

import com.example.dz.domain.model.PageTheme
import com.example.dz.domain.model.ProfileVisibility

data class SettingsUiState(
    val name: String = "",
    val avatarUrl: String? = null,
    val email: String = "",
    val membershipLabel: String = "Free plan",
    val useSerif: Boolean = false,
    val pageTheme: PageTheme = PageTheme.CREAM,
    val isAutoNightMode: Boolean = false,
    val isKeepScreenAwake: Boolean = false,
    // No download-network preference is stored anywhere yet, so this carries a default rather
    // than nothing, the same way the Ink screen showed something rather than a blank row.
    val isWifiOnlyDownloads: Boolean = true,
    /**
     * Edit Profile's Open or Private, which "Who sees my shelves" shows. `null` until a profile has
     * been read on this device, so the row says nothing rather than guess.
     */
    val profileVisibility: ProfileVisibility? = null,
    val isSigningOut: Boolean = false,
    val isDeleteConfirmationVisible: Boolean = false,
    val isDeletingAccount: Boolean = false,
    /** Why the last attempt to delete failed. Whenever this is set, the account still exists. */
    val deleteAccountError: String? = null,
    val isDailyGoalNudgeEnabled: Boolean = true,
    val isFriendActivityEnabled: Boolean = true,
    val isStoreOffersEnabled: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** Just back from a saved Edit Profile: show "Profile updated" over the list. */
    val showProfileUpdated: Boolean = false,
) {
    /** The header avatar's letter, shown when there is no photo, and under it while it loads. */
    val avatarInitial: String get() = name.trim().firstOrNull()?.uppercase() ?: "?"
}
