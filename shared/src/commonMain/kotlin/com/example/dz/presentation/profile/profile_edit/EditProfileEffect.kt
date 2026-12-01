package com.example.dz.presentation.profile.profile_edit

sealed interface EditProfileEffect {
    /** Leave without saving: nothing changed, or the changes were discarded. */
    data object NavigateBack : EditProfileEffect

    /** Saved. The screen behind says so ("Profile updated"). */
    data object Saved : EditProfileEffect

    /** To the Change email screen, which asks for the password only when the account has one. */
    data class OpenChangeEmail(val currentEmail: String, val asksPassword: Boolean) : EditProfileEffect
}
