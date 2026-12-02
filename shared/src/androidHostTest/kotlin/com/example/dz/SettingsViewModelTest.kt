package com.example.dz

import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.KtorAuthApi
import com.example.dz.data.repository.RemoteAuthRepository
import com.example.dz.data.repository.UserRepositoryImpl
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.ProfileVisibility
import com.example.dz.domain.model.ReaderPreferences
import com.example.dz.domain.repository.DeviceDataRepository
import com.example.dz.domain.repository.ReaderPreferencesRepository
import com.example.dz.domain.usecase.account.DeleteAccountUseCase
import com.example.dz.domain.usecase.auth.LogoutUseCase
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.settings.SettingsEffect
import com.example.dz.presentation.settings.SettingsEvent
import com.example.dz.presentation.settings.SettingsViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * "Who sees my shelves" shows the profile's Open or Private from Edit Profile. Sign-in does not
 * send it, so it comes from the session once a profile has been read, and from the server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun signedIn() = FakeLocalDataSource().apply {
        saveUserSession("u1", "Amelia Hart", "amelia@hart.co", "access", "refresh", true)
    }

    private fun viewModel(local: FakeLocalDataSource, server: FakeProfileRepository): SettingsViewModel {
        // Never called: signing out and deleting are covered elsewhere.
        val auth = RemoteAuthRepository(KtorAuthApi(HttpClient(MockEngine { respondError(HttpStatusCode.InternalServerError) }), "https://example.com"), local)
        return SettingsViewModel(
            GetProfileUseCase(UserRepositoryImpl(local)),
            DefaultPreferences,
            LogoutUseCase(auth),
            DeleteAccountUseCase(auth, NoDeviceData),
            GetEditableProfileUseCase(server),
        )
    }

    @Test
    fun `says nothing until a profile has been read`() = runTest(dispatcher) {
        val vm = viewModel(signedIn(), FakeProfileRepository())
        advanceUntilIdle()

        assertNull(vm.uiState.value.profileVisibility)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `opens with the visibility the session holds, even offline`() = runTest(dispatcher) {
        val local = signedIn().apply { setUserProfileExtras(null, null, null, "Private") }
        val vm = viewModel(local, FakeProfileRepository())
        advanceUntilIdle()

        assertEquals(ProfileVisibility.Private, vm.uiState.value.profileVisibility)
    }

    @Test
    fun `the server's answer replaces the session's`() = runTest(dispatcher) {
        val local = signedIn().apply { setUserProfileExtras(null, null, null, "Open") }
        val server = FakeProfileRepository(
            AppResult.Success(EditableProfile(name = "Amelia Hart", email = "amelia@hart.co", visibility = ProfileVisibility.Private))
        )
        val vm = viewModel(local, server)
        advanceUntilIdle()

        assertEquals(ProfileVisibility.Private, vm.uiState.value.profileVisibility)
        assertEquals(1, server.reads)
    }

    @Test
    fun `back from a save shows what the save left in the session`() = runTest(dispatcher) {
        val local = signedIn()
        val vm = viewModel(local, FakeProfileRepository())
        advanceUntilIdle()

        local.setUserProfileExtras(null, null, null, "Private")
        vm.onEvent(SettingsEvent.ProfileUpdated)
        advanceUntilIdle()

        assertEquals(ProfileVisibility.Private, vm.uiState.value.profileVisibility)
    }

    @Test
    fun `tapping the row opens Edit Profile at the visibility choice, where the setting lives`() = runTest(dispatcher) {
        val vm = viewModel(signedIn(), FakeProfileRepository())
        advanceUntilIdle()

        vm.onEvent(SettingsEvent.ShelvesPrivacyClicked)

        assertEquals(SettingsEffect.NavigateToProfileVisibility, vm.effects.first())
    }

    @Test
    fun `the Edit button opens Edit Profile at the top`() = runTest(dispatcher) {
        val vm = viewModel(signedIn(), FakeProfileRepository())
        advanceUntilIdle()

        vm.onEvent(SettingsEvent.EditProfileClicked)

        assertEquals(SettingsEffect.NavigateToEditProfile, vm.effects.first())
    }

    private object DefaultPreferences : ReaderPreferencesRepository {
        override fun get(): ReaderPreferences = ReaderPreferences()
        override fun save(preferences: ReaderPreferences) = error("unused")
    }

    private object NoDeviceData : DeviceDataRepository {
        override suspend fun eraseAccountData() = Unit
    }

    @Test
    fun `back from an email change shows the new address, without saying the profile was saved`() = runTest(dispatcher) {
        val local = signedIn()
        val vm = viewModel(local, FakeProfileRepository())
        advanceUntilIdle()
        assertEquals("amelia@hart.co", vm.uiState.value.email)

        local.saveUserSession("u1", "Amelia Hart", "amelia@new.co", "access", "refresh", true)
        vm.onEvent(SettingsEvent.AccountChanged)
        advanceUntilIdle()

        assertEquals("amelia@new.co", vm.uiState.value.email)
        assertEquals(false, vm.uiState.value.showProfileUpdated)
    }
}
