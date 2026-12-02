package com.example.dz.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.repository.ReaderPreferencesRepository
import com.example.dz.domain.usecase.account.DeleteAccountUseCase
import com.example.dz.domain.usecase.auth.LogoutUseCase
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.UserProfile
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val getProfile: GetProfileUseCase,
    private val readerPreferences: ReaderPreferencesRepository,
    private val logout: LogoutUseCase,
    private val deleteAccount: DeleteAccountUseCase,
    private val getEditableProfile: GetEditableProfileUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SettingsEffect>()
    val effects = _effects.asSharedFlow()

    init {
        // The server is asked after the session has been shown, never alongside it, so its answer
        // is always the last word and the session's older values cannot land on top of it.
        viewModelScope.launch {
            showSession()
            refreshFromServer()
        }
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            SettingsEvent.BackClicked -> emitEffect(SettingsEffect.NavigateBack)
            // Who sees the shelves is the profile's Open or Private, which lives in Edit Profile.
            SettingsEvent.EditProfileClicked -> emitEffect(SettingsEffect.NavigateToEditProfile)
            SettingsEvent.ShelvesPrivacyClicked -> emitEffect(SettingsEffect.NavigateToProfileVisibility)
            SettingsEvent.SignOutClicked -> signOut()
            SettingsEvent.DeleteAccountClicked -> _uiState.update {
                if (it.isSigningOut) it
                else it.copy(isDeleteConfirmationVisible = true, deleteAccountError = null)
            }
            SettingsEvent.DeleteAccountDismissed -> _uiState.update {
                if (it.isDeletingAccount) it
                else it.copy(isDeleteConfirmationVisible = false, deleteAccountError = null)
            }
            SettingsEvent.DeleteAccountConfirmed -> confirmDeletion()
            is SettingsEvent.AutoNightModeToggled -> _uiState.update { it.copy(isAutoNightMode = event.enabled) }
            is SettingsEvent.KeepScreenAwakeToggled -> _uiState.update { it.copy(isKeepScreenAwake = event.enabled) }
            is SettingsEvent.DailyGoalNudgeToggled -> _uiState.update { it.copy(isDailyGoalNudgeEnabled = event.enabled) }
            is SettingsEvent.FriendActivityToggled -> _uiState.update { it.copy(isFriendActivityEnabled = event.enabled) }
            is SettingsEvent.StoreOffersToggled -> _uiState.update { it.copy(isStoreOffersEnabled = event.enabled) }
            // The save has already written what changed to the session, so that is all to read.
            SettingsEvent.ProfileUpdated -> {
                _uiState.update { it.copy(showProfileUpdated = true) }
                viewModelScope.launch { showSession() }
            }
            SettingsEvent.ProfileUpdatedShown -> _uiState.update { it.copy(showProfileUpdated = false) }
            SettingsEvent.AccountChanged -> viewModelScope.launch { showSession() }
            SettingsEvent.TypeAndThemeClicked,
            SettingsEvent.DownloadsClicked,
            SettingsEvent.HelpClicked,
            SettingsEvent.TermsClicked -> Unit
        }
    }

    /** What this device already knows: the session and the reader preferences. Instant. */
    private suspend fun showSession() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        val prefs = readerPreferences.get()
        when (val result = getProfile()) {
            is AppResult.Success -> _uiState.update {
                it.withIdentity(result.data).copy(
                    membershipLabel = result.data.membershipPlan?.title ?: "Free plan",
                    useSerif = prefs.useSerif,
                    pageTheme = prefs.pageTheme,
                    isLoading = false,
                    errorMessage = null
                )
            }
            is AppResult.Error -> _uiState.update {
                it.copy(
                    useSerif = prefs.useSerif,
                    pageTheme = prefs.pageTheme,
                    isLoading = false,
                    errorMessage = result.error.toPresentationMessage()
                )
            }
        }
    }

    /**
     * Sign-in does not send the profile's visibility, so this is how it first arrives, along with
     * any name, photo or address changed on another device. Reading the profile also writes it to
     * the session for next time. A failure is quiet: the screen keeps what the session had.
     */
    private suspend fun refreshFromServer() {
        val profile = (getEditableProfile() as? AppResult.Success)?.data ?: return
        _uiState.update { it.withIdentity(profile) }
    }

    private fun SettingsUiState.withIdentity(profile: UserProfile) = copy(
        name = profile.user.name,
        avatarUrl = profile.user.avatarUrl,
        email = profile.user.email.orEmpty(),
        profileVisibility = profile.visibility,
    )

    private fun SettingsUiState.withIdentity(profile: EditableProfile) = copy(
        name = profile.name,
        avatarUrl = profile.avatarUrl,
        email = profile.email ?: email,
        profileVisibility = profile.visibility,
    )

    /**
     * Revoking the session on the server needs a round trip, so the button is held until it
     * returns. The local session is cleared either way — [LogoutUseCase] never reports failure.
     */
    private fun signOut() {
        if (_uiState.value.isSigningOut || _uiState.value.isDeletingAccount) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningOut = true) }
            logout()
            _uiState.update { it.copy(isSigningOut = false) }
            _effects.emit(SettingsEffect.NavigateToLogin)
        }
    }

    /**
     * The dialog stays up until the server answers — closing it sooner would suggest the account
     * is gone when it may not be. A failure keeps it open with the reason, because the account and
     * everything on the device are still there to try again with.
     *
     * Success leaves the dialog busy on purpose: the screen is about to be torn down, and the
     * dialog should go with it rather than hand back the settings of an account that is gone.
     */
    private fun confirmDeletion() {
        if (_uiState.value.isDeletingAccount) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingAccount = true, deleteAccountError = null) }
            when (val result = deleteAccount()) {
                is AppResult.Success -> _effects.emit(SettingsEffect.NavigateToLogin)
                is AppResult.Error -> _uiState.update {
                    it.copy(isDeletingAccount = false, deleteAccountError = result.error.deletionMessage())
                }
            }
        }
    }

    private fun emitEffect(effect: SettingsEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}

/**
 * A refused session has already been cleared on this device by the time the error arrives, so
 * the only way forward is signing in again; the generic "sign in to continue" would not say why.
 */
private fun AppError.deletionMessage(): String =
    if (this == AppError.Unauthorized) {
        "Your session has ended. Sign in again to delete your account."
    } else {
        toPresentationMessage()
    }
