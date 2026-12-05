package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.remote.api.KtorAuthApi
import com.example.dz.data.repository.RemoteAuthRepository
import com.example.dz.data.repository.UserRepositoryImpl
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.ProfileImage
import com.example.dz.domain.model.ReadingGoal
import com.example.dz.domain.model.SpecialityKind
import com.example.dz.domain.model.UsernameAvailability
import com.example.dz.domain.repository.GoalRepository
import com.example.dz.domain.repository.ProfileRepository
import com.example.dz.domain.usecase.auth.LogoutUseCase
import com.example.dz.domain.usecase.goal.GetReadingGoalUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.presentation.profile.ProfileEvent
import com.example.dz.presentation.profile.ProfileViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * Profile shows the banner and speciality from the session at once, then asks the server, which
 * is the only place they come from (sign-in does not send them).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val serverProfile = EditableProfile(
        name = "Amelia Hart",
        avatarUrl = "https://cdn/photo.jpg",
        bannerUrl = "https://cdn/banner.jpg",
        speciality = "Literature at UCL",
        specialityKind = SpecialityKind.Study,
    )

    /** Answers with [answer], once [gate] is opened; counts the calls. */
    private class ServerProfile(var answer: AppResult<EditableProfile>) : ProfileRepository {
        var calls = 0
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun getEditableProfile(): AppResult<EditableProfile> {
            calls++
            gate?.await()
            return answer
        }

        override suspend fun saveEditableProfile(profile: EditableProfile) = error("unused")
        override suspend fun checkUsername(username: String): AppResult<UsernameAvailability> = error("unused")
        override suspend fun uploadImage(image: ProfileImage, jpeg: ByteArray) = error("unused")
        override suspend fun removeImage(image: ProfileImage) = error("unused")
        override suspend fun startEmailChange(newEmail: String, currentPassword: String?) = error("unused")
        override suspend fun confirmEmailChange(code: String) = error("unused")
    }

    private object NoGoals : GoalRepository {
        override suspend fun getGoal(targetMinutes: Int): AppResult<ReadingGoal> = AppResult.Error(AppError.NotFound)
        override suspend fun recordSession(bookId: String, seconds: Long): AppResult<Unit> = AppResult.Success(Unit)
    }

    private fun signedIn() = FakeLocalDataSource().apply {
        saveUserSession("u1", "Amelia Hart", "amelia@hart.co", "access", "refresh", true)
    }

    private fun viewModel(
        local: FakeLocalDataSource,
        server: ServerProfile,
        membership: com.example.dz.domain.repository.MembershipRepository? = null,
    ): ProfileViewModel {
        val users = UserRepositoryImpl(local)
        // Never called: sign-out is not part of these tests.
        val auth = RemoteAuthRepository(KtorAuthApi(HttpClient(MockEngine { respondError(HttpStatusCode.InternalServerError) }), "https://example.com"), local)
        return ProfileViewModel(
            GetProfileUseCase(users, membership),
            GetReadingGoalUseCase(NoGoals, users),
            GetFriendsUseCase(FakeSocialRepository()),
            LogoutUseCase(auth),
            GetEditableProfileUseCase(server),
        )
    }

    @Test
    fun `coming back from Membership shows the new plan`() = runTest(dispatcher) {
        val local = signedIn()
        val ledger = com.example.dz.data.billing.PurchaseLedger(local)
        val membership = com.example.dz.data.repository.MembershipRepositoryImpl(
            com.example.dz.data.billing.FakeStoreBilling(), ledger,
        )
        val vm = viewModel(local, ServerProfile(AppResult.Success(serverProfile)), membership)
        advanceUntilIdle()
        assertEquals("Free plan", vm.uiState.value.membershipLabel)

        ledger.add(
            com.example.dz.domain.model.PurchaseRecord(
                "TEST-1", com.example.dz.domain.billing.DzProducts.PREMIUM_MONTHLY,
                com.example.dz.domain.model.PurchasedItem.Premium(
                    com.example.dz.domain.billing.StorePeriod(1, com.example.dz.domain.billing.StorePeriod.PeriodUnit.Month), null,
                ),
                "$7.99", com.example.dz.core.time.currentEpochMillis(), com.example.dz.domain.billing.StoreName.Fake,
            )
        )
        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()
        assertEquals("dz Premium", vm.uiState.value.membershipLabel)
    }

    @Test
    fun `opens with the banner and speciality the session holds`() = runTest(dispatcher) {
        val local = signedIn().apply { setUserProfileExtras("https://cdn/old-banner.jpg", "Book editor", "Work", "Open") }
        val server = ServerProfile(AppResult.Success(serverProfile)).apply { gate = CompletableDeferred() }
        val vm = viewModel(local, server)

        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()

        // The server has not answered yet: what the session had is on screen.
        val state = vm.uiState.value
        assertEquals("https://cdn/old-banner.jpg", state.bannerUrl)
        assertEquals("Book editor", state.speciality)
        assertEquals(SpecialityKind.Work, state.specialityKind)
    }

    @Test
    fun `the server's answer replaces it`() = runTest(dispatcher) {
        val server = ServerProfile(AppResult.Success(serverProfile))
        val vm = viewModel(signedIn(), server)

        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("https://cdn/banner.jpg", state.bannerUrl)
        assertEquals("https://cdn/photo.jpg", state.avatarUrl)
        assertEquals("Literature at UCL", state.speciality)
        assertEquals(SpecialityKind.Study, state.specialityKind)
    }

    @Test
    fun `an unreachable server leaves the session's values and says nothing`() = runTest(dispatcher) {
        val local = signedIn().apply { setUserProfileExtras("https://cdn/old-banner.jpg", "Book editor", "Work", "Open") }
        val vm = viewModel(local, ServerProfile(AppResult.Error(AppError.Network)))

        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()

        assertEquals("https://cdn/old-banner.jpg", vm.uiState.value.bannerUrl)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `no speciality means no line`() = runTest(dispatcher) {
        val server = ServerProfile(AppResult.Success(serverProfile.copy(speciality = null, specialityKind = SpecialityKind.Work)))
        val vm = viewModel(signedIn(), server)

        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()

        assertNull(vm.uiState.value.speciality)
        assertNull(vm.uiState.value.specialityKind)
    }

    @Test
    fun `coming back asks the server again`() = runTest(dispatcher) {
        val server = ServerProfile(AppResult.Success(serverProfile))
        val vm = viewModel(signedIn(), server)

        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()
        vm.onEvent(ProfileEvent.Resumed)
        advanceUntilIdle()

        assertEquals(2, server.calls)
    }
}
