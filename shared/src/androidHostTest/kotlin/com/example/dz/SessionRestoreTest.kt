package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.ReaderPreferences
import com.example.dz.domain.model.User
import com.example.dz.domain.model.UserProfile
import com.example.dz.domain.repository.AuthRepository
import com.example.dz.domain.repository.DeviceDataRepository
import com.example.dz.domain.repository.ReaderPreferencesRepository
import com.example.dz.domain.repository.UserRepository
import com.example.dz.domain.usecase.account.DeleteAccountUseCase
import com.example.dz.domain.usecase.auth.GetCurrentUserUseCase
import com.example.dz.domain.usecase.auth.LogoutUseCase
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.settings.SettingsEffect
import com.example.dz.presentation.settings.SettingsEvent
import com.example.dz.presentation.settings.SettingsViewModel
import com.example.dz.presentation.splash.SplashEffect
import com.example.dz.presentation.splash.SplashViewModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Covers what a stored session is actually worth: the splash restores it instead of asking for a
 * password again, and signing out disposes of it.
 *
 * These run on virtual time, so the splash's deliberate pause costs the suite nothing.
 */
class SessionRestoreTest {

    @BeforeTest
    fun installMainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun removeMainDispatcher() = Dispatchers.resetMain()

    private class FakeAuthRepository(
        private var currentUser: User? = null,
        private val currentUserResult: AppResult<User?>? = null
    ) : AuthRepository {
        var logoutCalls = 0
            private set

        override suspend fun login(email: String, password: String): AppResult<User> =
            AppResult.Error(AppError.Unauthorized)

        override suspend fun signUp(name: String, email: String, password: String): AppResult<User> =
            AppResult.Error(AppError.Unauthorized)

        override suspend fun signInWithGoogle(idToken: String): AppResult<User> =
            AppResult.Error(AppError.Unauthorized)

        override suspend fun verifyEmail(email: String, code: String): AppResult<Unit> =
            AppResult.Success(Unit)

        override suspend fun resendVerificationCode(email: String): AppResult<Unit> =
            AppResult.Success(Unit)

        override suspend fun requestPasswordReset(email: String): AppResult<Unit> =
            AppResult.Success(Unit)

        override suspend fun resetPassword(
            email: String,
            code: String,
            newPassword: String,
        ): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun logout(): AppResult<Unit> {
            logoutCalls++
            currentUser = null
            return AppResult.Success(Unit)
        }

        override suspend fun deleteAccount(): AppResult<Unit> {
            currentUser = null
            return AppResult.Success(Unit)
        }

        override suspend fun getCurrentUser(): AppResult<User?> =
            currentUserResult ?: AppResult.Success(currentUser)
    }

    @Test
    fun `a stored session opens the app on home`() = runTest {
        val repository = FakeAuthRepository(currentUser = User(id = "u-1", name = "Ada", email = "ada@example.com", emailVerified = true))
        val viewModel = SplashViewModel(GetCurrentUserUseCase(repository), FakeLocalDataSource(), noCatalogueWarmUp())

        assertEquals(SplashEffect.NavigateToHome, viewModel.effects.first())
    }

    @Test
    fun `no session falls through to onboarding`() = runTest {
        val viewModel = SplashViewModel(
            GetCurrentUserUseCase(FakeAuthRepository(currentUser = null)),
            FakeLocalDataSource(),
            noCatalogueWarmUp(),
        )

        assertEquals(SplashEffect.NavigateToOnboarding, viewModel.effects.first())
    }

    @Test
    fun `onboarding is not shown twice, and a returning reader gets sign-in`() = runTest {
        val local = FakeLocalDataSource().apply { setOnboardingCompleted(true) }
        val viewModel = SplashViewModel(
            GetCurrentUserUseCase(FakeAuthRepository(currentUser = null)),
            local,
            noCatalogueWarmUp(),
        )

        assertEquals(SplashEffect.NavigateToLogin, viewModel.effects.first())
    }

    @Test
    fun `a broken session is not treated as a signed-in one`() = runTest {
        val repository = FakeAuthRepository(currentUserResult = AppResult.Error(AppError.Unauthorized))
        val viewModel = SplashViewModel(GetCurrentUserUseCase(repository), FakeLocalDataSource(), noCatalogueWarmUp())

        assertEquals(SplashEffect.NavigateToOnboarding, viewModel.effects.first())
    }

    @Test
    fun `signing out clears the session and returns to login`() = runTest {
        val repository = FakeAuthRepository(currentUser = User(id = "u-1", name = "Ada"))
        val viewModel = SettingsViewModel(
            GetProfileUseCase(StubUserRepository),
            StubReaderPreferencesRepository,
            LogoutUseCase(repository),
            DeleteAccountUseCase(repository, NothingOnDevice),
            GetEditableProfileUseCase(FakeProfileRepository()),
        )

        viewModel.onEvent(SettingsEvent.SignOutClicked)

        assertEquals(SettingsEffect.NavigateToLogin, viewModel.effects.first())
        assertEquals(1, repository.logoutCalls, "sign out must reach the repository, not just navigate")
        assertTrue(repository.getCurrentUser().let { it is AppResult.Success && it.data == null })
    }
}

private object NothingOnDevice : DeviceDataRepository {
    override suspend fun eraseAccountData() = Unit
}

/** Settings loads a profile and reader prefs on init; neither is what these tests are about. */
private object StubUserRepository : UserRepository {
    override suspend fun getProfile(): AppResult<UserProfile> =
        AppResult.Success(UserProfile(user = User(id = "u-1", name = "Ada")))
    override suspend fun updateProfile(profile: UserProfile): AppResult<UserProfile> =
        error("not part of session restore")
}

private object StubReaderPreferencesRepository : ReaderPreferencesRepository {
    override fun get(): ReaderPreferences = ReaderPreferences()
    override fun save(preferences: ReaderPreferences) = error("not part of session restore")
}
