package com.example.dz.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dz.core.result.AppResult
import com.example.dz.domain.usecase.auth.LogoutUseCase
import com.example.dz.domain.usecase.goal.GetReadingGoalUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.UserProfile
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.mvi.toPresentationMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val getProfile: GetProfileUseCase,
    private val getReadingGoal: GetReadingGoalUseCase,
    private val getFriends: GetFriendsUseCase,
    private val logout: LogoutUseCase,
    /** The profile from the server: the only source of the banner and speciality. */
    private val getEditableProfile: GetEditableProfileUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProfileUiState(isLoading = true))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ProfileEffect>()
    val effects = _effects.asSharedFlow()

    init {
        load()
    }

    fun onEvent(event: ProfileEvent) {
        when (event) {
            ProfileEvent.SettingsClicked -> emitEffect(ProfileEffect.NavigateToSettings)
            ProfileEvent.FriendsClicked -> emitEffect(ProfileEffect.NavigateToFriends)
            ProfileEvent.InviteClicked -> emitEffect(ProfileEffect.NavigateToInviteFriends)
            ProfileEvent.ReadingGoalClicked -> emitEffect(ProfileEffect.NavigateToReadingGoal)
            ProfileEvent.MembershipClicked -> emitEffect(ProfileEffect.NavigateToMembership)
            ProfileEvent.NotificationsClicked -> emitEffect(ProfileEffect.NavigateToNotifications)
            ProfileEvent.SignOutClicked -> signOut()
            ProfileEvent.Resumed -> {
                refreshIdentity()
                refreshFromServer()
            }
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            // Who the reader is comes first and only once, from the session on this device, which
            // is instant. The slower calls below never write it, so however long they take they
            // cannot put back a name, photo or banner that a refresh has since replaced.
            val profileResult = getProfile()
            val profile = (profileResult as? AppResult.Success)?.data
            _uiState.update {
                val withIdentity = if (profile != null) it.withIdentity(profile) else it
                withIdentity.copy(
                    booksOwned = profile?.booksRead ?: 0,
                    membershipLabel = profile.membershipLabel(),
                    // A stale streak or a quiet friends row is not worth an error banner over
                    // an otherwise-loaded profile — only the identity read failing is.
                    errorMessage = (profileResult as? AppResult.Error)?.error?.toPresentationMessage(),
                )
            }

            // Independent sources, fetched together rather than one after another — see Home's
            // ViewModel, which the same calls are copied from.
            coroutineScope {
                val goalAsync = async { getReadingGoal() }
                val friendsAsync = async { getFriends() }

                val goalResult = goalAsync.await()
                val friends = (friendsAsync.await() as? AppResult.Success)?.data.orEmpty()

                _uiState.update {
                    it.copy(
                        readingGoal = (goalResult as? AppResult.Success)?.data,
                        friends = friends.take(2).map { friend -> friend.toProfileFriendUi() },
                        isLoading = false,
                    )
                }
            }
        }
    }

    /**
     * The identity only, from the session on this device. Profile stays alive under Settings and
     * Edit Profile, so without this it would come back showing what it loaded first.
     */
    private fun refreshIdentity() {
        viewModelScope.launch {
            val profile = (getProfile() as? AppResult.Success)?.data ?: return@launch
            // The plan too: coming back from Membership is the moment it is most likely to change.
            _uiState.update { it.withIdentity(profile).copy(membershipLabel = profile.membershipLabel()) }
        }
    }

    private var serverRefresh: Job? = null

    /**
     * Asks the server for the profile and shows what it says. Sign-in does not send the banner or
     * speciality, so this is how they first arrive; reading the profile also writes them to the
     * session, so the next open shows them straight away. A failure is quiet: the screen keeps
     * what the session had, which is the right thing to show offline.
     */
    private fun refreshFromServer() {
        if (serverRefresh?.isActive == true) return
        serverRefresh = viewModelScope.launch {
            val profile = (getEditableProfile() as? AppResult.Success)?.data ?: return@launch
            _uiState.update { it.withIdentity(profile) }
        }
    }

    private fun ProfileUiState.withIdentity(profile: UserProfile) = copy(
        name = profile.user.name,
        avatarUrl = profile.user.avatarUrl,
        bannerUrl = profile.bannerUrl,
        speciality = profile.speciality,
        specialityKind = profile.specialityKind,
    )

    private fun ProfileUiState.withIdentity(profile: EditableProfile) = copy(
        name = profile.name,
        avatarUrl = profile.avatarUrl,
        bannerUrl = profile.bannerUrl,
        speciality = profile.speciality,
        specialityKind = profile.specialityKind.takeIf { profile.speciality != null },
    )

    private fun signOut() {
        if (_uiState.value.isSigningOut) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningOut = true) }
            logout()
            emitEffect(ProfileEffect.NavigateToLogin)
        }
    }

    private fun emitEffect(effect: ProfileEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }
}

private fun UserProfile?.membershipLabel(): String = this?.membershipPlan?.title ?: "Free plan"
