package com.example.dz.presentation.profile.change_email

import com.example.dz.presentation.auth.verification.VERIFICATION_CODE_LENGTH
import com.example.dz.presentation.auth.verification.VERIFICATION_RESEND_SECONDS

/** The two halves of the flow: where to, then the code that proves it. */
enum class ChangeEmailStep { Address, Code }

/**
 * Moving the account to a new email.
 *
 * The current password is held here, in memory only, for as long as the screen is open: asking
 * for another code needs it again, and making the reader type it twice would be worse than
 * keeping it for a minute.
 */
data class ChangeEmailUiState(
    val currentEmail: String = "",
    /** False for an account made through Google, which has no password to give. */
    val asksPassword: Boolean = true,
    val step: ChangeEmailStep = ChangeEmailStep.Address,
    val newEmail: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    /** Where the code was sent; the address step's field may be edited after, so kept apart. */
    val sentTo: String = "",
    val code: String = "",
    val secondsLeft: Int = 0,
    /** A code is being asked for. */
    val isSending: Boolean = false,
    /** A code is being checked. */
    val isConfirming: Boolean = false,
    val errorMessage: String? = null,
) {
    val canSend: Boolean
        get() = newEmail.isNotBlank() && (!asksPassword || password.isNotEmpty()) && !isSending

    val isComplete: Boolean get() = code.length == VERIFICATION_CODE_LENGTH

    val canResend: Boolean get() = secondsLeft == 0 && !isSending && !isConfirming

    /** m:ss, as on the sign-up code screen. */
    val countdown: String
        get() = "${secondsLeft / 60}:${(secondsLeft % 60).toString().padStart(2, '0')}"

    companion object {
        const val RESEND_SECONDS = VERIFICATION_RESEND_SECONDS
    }
}

sealed interface ChangeEmailEvent {
    data class NewEmailChanged(val value: String) : ChangeEmailEvent
    data class PasswordChanged(val value: String) : ChangeEmailEvent
    data object SendCodeClicked : ChangeEmailEvent
    data class CodeChanged(val code: String) : ChangeEmailEvent
    data object ConfirmClicked : ChangeEmailEvent
    data object ResendClicked : ChangeEmailEvent

    /** On the code step this returns to the address step, so a typo there is one edit away. */
    data object BackClicked : ChangeEmailEvent
}

sealed interface ChangeEmailEffect {
    data object NavigateBack : ChangeEmailEffect

    /** The account now signs in with [email]. Edit Profile shows it on the way back. */
    data class Changed(val email: String) : ChangeEmailEffect
}
