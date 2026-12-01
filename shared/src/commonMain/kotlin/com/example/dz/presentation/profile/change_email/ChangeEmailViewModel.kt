package com.example.dz.presentation.profile.change_email

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.usecase.user.ConfirmEmailChangeUseCase
import com.example.dz.domain.usecase.user.StartEmailChangeUseCase
import com.example.dz.presentation.auth.verification.VERIFICATION_CODE_LENGTH
import com.example.dz.presentation.mvi.toPresentationMessage
import com.example.dz.presentation.mvi.validateEmail
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Two steps on one screen: the new address (and the current password, when the account has one),
 * then the code mailed there. One view model rather than two screens so the password can be used
 * again for "Send a new code" without travelling through navigation.
 *
 * The server checks everything; this only catches what would waste a round trip — an address that
 * is not one, or the one the account already has.
 */
class ChangeEmailViewModel(
    currentEmail: String,
    asksPassword: Boolean,
    private val startEmailChange: StartEmailChangeUseCase,
    private val confirmEmailChange: ConfirmEmailChangeUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChangeEmailUiState(currentEmail = currentEmail, asksPassword = asksPassword)
    )
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ChangeEmailEffect>()
    val effects = _effects.asSharedFlow()

    private var timerJob: Job? = null

    fun onEvent(event: ChangeEmailEvent) {
        when (event) {
            is ChangeEmailEvent.NewEmailChanged ->
                _uiState.update { it.copy(newEmail = event.value, emailError = null, errorMessage = null) }
            is ChangeEmailEvent.PasswordChanged ->
                _uiState.update { it.copy(password = event.value, passwordError = null, errorMessage = null) }
            ChangeEmailEvent.SendCodeClicked -> sendFirstCode()
            is ChangeEmailEvent.CodeChanged -> onCodeChanged(event.code)
            ChangeEmailEvent.ConfirmClicked -> confirm()
            ChangeEmailEvent.ResendClicked -> resend()
            ChangeEmailEvent.BackClicked -> back()
        }
    }

    private fun sendFirstCode() {
        val state = _uiState.value
        if (!state.canSend) return
        val email = state.newEmail.trim()

        validateEmail(email)?.let { invalid ->
            _uiState.update { it.copy(emailError = invalid) }
            return
        }
        if (email.equals(state.currentEmail.trim(), ignoreCase = true)) {
            _uiState.update { it.copy(emailError = AppError.Profile(AppError.ProfileReason.SameEmail).toPresentationMessage()) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null, emailError = null, passwordError = null) }
            when (val result = startEmailChange(email, state.passwordOrNull())) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(isSending = false, step = ChangeEmailStep.Code, sentTo = email, code = "")
                    }
                    startResendTimer()
                }
                is AppResult.Error -> _uiState.update { it.withSendError(result.error) }
            }
        }
    }

    private fun resend() {
        val state = _uiState.value
        if (state.step != ChangeEmailStep.Code || !state.canResend) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null, code = "") }
            val result = startEmailChange(state.sentTo, state.passwordOrNull())
            _uiState.update {
                it.copy(isSending = false, errorMessage = (result as? AppResult.Error)?.error?.toPresentationMessage())
            }
            // Restarted whatever the outcome, so a refusal does not leave the link inviting a
            // send the server would refuse again.
            startResendTimer()
        }
    }

    private fun onCodeChanged(code: String) {
        if (code.length <= VERIFICATION_CODE_LENGTH && code.all { it.isDigit() }) {
            _uiState.update { it.copy(code = code, errorMessage = null) }
        }
    }

    private fun confirm() {
        val state = _uiState.value
        if (state.step != ChangeEmailStep.Code || !state.isComplete || state.isConfirming || state.isSending) return

        viewModelScope.launch {
            _uiState.update { it.copy(isConfirming = true, errorMessage = null) }
            when (val result = confirmEmailChange(state.code)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isConfirming = false) }
                    _effects.emit(ChangeEmailEffect.Changed(result.data.email ?: state.sentTo))
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(
                        isConfirming = false,
                        // Cleared so a refused code can be retyped without deleting it first.
                        code = "",
                        errorMessage = result.error.toPresentationMessage(),
                    )
                }
            }
        }
    }

    private fun back() {
        val state = _uiState.value
        if (state.isConfirming) return
        if (state.step == ChangeEmailStep.Code) {
            timerJob?.cancel()
            // The code already sent stays live on the server; going back and asking again for the
            // same or another address simply replaces it.
            _uiState.update { it.copy(step = ChangeEmailStep.Address, code = "", errorMessage = null) }
        } else {
            viewModelScope.launch { _effects.emit(ChangeEmailEffect.NavigateBack) }
        }
    }

    /** Puts each refusal beside the field it is about, and anything else under the button. */
    private fun ChangeEmailUiState.withSendError(error: AppError): ChangeEmailUiState {
        val message = error.toPresentationMessage()
        val reason = (error as? AppError.Profile)?.reason
        return when (reason) {
            AppError.ProfileReason.WrongPassword -> copy(isSending = false, passwordError = message)
            AppError.ProfileReason.SameEmail,
            AppError.ProfileReason.EmailTaken -> copy(isSending = false, emailError = message)
            // The server's validation is the only thing that refuses here once the address has
            // passed this screen's own check, so it is the address it disliked.
            AppError.ProfileReason.Invalid ->
                copy(isSending = false, emailError = AppError.Auth(AppError.AuthReason.InvalidEmail).toPresentationMessage())
            else -> copy(isSending = false, errorMessage = message)
        }
    }

    private fun ChangeEmailUiState.passwordOrNull(): String? = password.takeIf { asksPassword }

    private fun startResendTimer() {
        timerJob?.cancel()
        _uiState.update { it.copy(secondsLeft = ChangeEmailUiState.RESEND_SECONDS) }
        timerJob = viewModelScope.launch {
            while (_uiState.value.secondsLeft > 0) {
                delay(1000)
                _uiState.update { it.copy(secondsLeft = it.secondsLeft - 1) }
            }
        }
    }
}
