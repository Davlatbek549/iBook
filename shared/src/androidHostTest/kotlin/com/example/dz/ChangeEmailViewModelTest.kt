package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.usecase.user.ConfirmEmailChangeUseCase
import com.example.dz.domain.usecase.user.StartEmailChangeUseCase
import com.example.dz.presentation.profile.change_email.ChangeEmailEffect
import com.example.dz.presentation.profile.change_email.ChangeEmailEvent
import com.example.dz.presentation.profile.change_email.ChangeEmailStep
import com.example.dz.presentation.profile.change_email.ChangeEmailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Changing the email: the new address and password first, then the code mailed there. Errors land
 * beside the field they are about, and the password is reused for "Resend code".
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChangeEmailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(server: FakeProfileRepository, asksPassword: Boolean = true) =
        ChangeEmailViewModel(
            currentEmail = "amelia@hart.co",
            asksPassword = asksPassword,
            startEmailChange = StartEmailChangeUseCase(server),
            confirmEmailChange = ConfirmEmailChangeUseCase(server),
        )

    private fun TestScope.onCodeStep(server: FakeProfileRepository): ChangeEmailViewModel {
        val vm = viewModel(server)
        vm.onEvent(ChangeEmailEvent.NewEmailChanged(" amelia@new.co "))
        vm.onEvent(ChangeEmailEvent.PasswordChanged("secret-pass"))
        vm.onEvent(ChangeEmailEvent.SendCodeClicked)
        runCurrent()
        return vm
    }

    @Test
    fun `sending needs an address, and the password when the account has one`() = runTest(dispatcher) {
        val vm = viewModel(FakeProfileRepository())
        assertFalse(vm.uiState.value.canSend)
        vm.onEvent(ChangeEmailEvent.NewEmailChanged("amelia@new.co"))
        assertFalse(vm.uiState.value.canSend)
        vm.onEvent(ChangeEmailEvent.PasswordChanged("secret-pass"))
        assertTrue(vm.uiState.value.canSend)

        val google = viewModel(FakeProfileRepository(), asksPassword = false)
        google.onEvent(ChangeEmailEvent.NewEmailChanged("amelia@new.co"))
        assertTrue(google.uiState.value.canSend)
    }

    @Test
    fun `a code is asked for the trimmed address with the password, then the code step opens`() = runTest(dispatcher) {
        val server = FakeProfileRepository()
        val vm = onCodeStep(server)

        assertEquals(listOf("start amelia@new.co secret-pass"), server.emailChangeCalls)
        val state = vm.uiState.value
        assertEquals(ChangeEmailStep.Code, state.step)
        assertEquals("amelia@new.co", state.sentTo)
        assertEquals(60, state.secondsLeft)
        assertFalse(state.canResend)
    }

    @Test
    fun `an account without a password sends none`() = runTest(dispatcher) {
        val server = FakeProfileRepository()
        val vm = viewModel(server, asksPassword = false)
        vm.onEvent(ChangeEmailEvent.NewEmailChanged("amelia@new.co"))
        vm.onEvent(ChangeEmailEvent.SendCodeClicked)
        runCurrent()

        assertEquals(listOf("start amelia@new.co -"), server.emailChangeCalls)
    }

    @Test
    fun `an address that is not one, or is the current one, never reaches the server`() = runTest(dispatcher) {
        val server = FakeProfileRepository()
        val vm = viewModel(server)
        vm.onEvent(ChangeEmailEvent.PasswordChanged("secret-pass"))

        vm.onEvent(ChangeEmailEvent.NewEmailChanged("not-an-email"))
        vm.onEvent(ChangeEmailEvent.SendCodeClicked)
        runCurrent()
        assertNotNull(vm.uiState.value.emailError)

        vm.onEvent(ChangeEmailEvent.NewEmailChanged("AMELIA@hart.co"))
        vm.onEvent(ChangeEmailEvent.SendCodeClicked)
        runCurrent()
        assertEquals("That's already your email.", vm.uiState.value.emailError)

        assertTrue(server.emailChangeCalls.isEmpty())
        assertEquals(ChangeEmailStep.Address, vm.uiState.value.step)
    }

    @Test
    fun `a wrong password is shown on the password, a taken address on the address`() = runTest(dispatcher) {
        val server = FakeProfileRepository(startAnswer = AppResult.Error(AppError.Profile(AppError.ProfileReason.WrongPassword)))
        val vm = viewModel(server)
        vm.onEvent(ChangeEmailEvent.NewEmailChanged("amelia@new.co"))
        vm.onEvent(ChangeEmailEvent.PasswordChanged("wrong"))
        vm.onEvent(ChangeEmailEvent.SendCodeClicked)
        runCurrent()
        assertEquals("That password isn't right.", vm.uiState.value.passwordError)
        assertNull(vm.uiState.value.emailError)

        server.startAnswer = AppResult.Error(AppError.Profile(AppError.ProfileReason.EmailTaken))
        vm.onEvent(ChangeEmailEvent.PasswordChanged("secret-pass"))
        vm.onEvent(ChangeEmailEvent.SendCodeClicked)
        runCurrent()
        assertEquals("Another account already uses that email.", vm.uiState.value.emailError)
        assertNull(vm.uiState.value.passwordError)
        assertEquals(ChangeEmailStep.Address, vm.uiState.value.step)
    }

    @Test
    fun `the right code finishes with the address the server now holds`() = runTest(dispatcher) {
        val server = FakeProfileRepository(
            confirmAnswer = AppResult.Success(EditableProfile(name = "Amelia", email = "amelia@new.co", emailVerified = true)),
        )
        val vm = onCodeStep(server)
        val effect = nextEffect(vm)

        vm.onEvent(ChangeEmailEvent.CodeChanged("123456"))
        vm.onEvent(ChangeEmailEvent.ConfirmClicked)
        runCurrent()

        assertEquals(ChangeEmailEffect.Changed("amelia@new.co"), effect.await())
        assertEquals("confirm 123456", server.emailChangeCalls.last())
    }

    @Test
    fun `a wrong code is cleared for retyping and says so`() = runTest(dispatcher) {
        val server = FakeProfileRepository(confirmAnswer = AppResult.Error(AppError.Profile(AppError.ProfileReason.WrongCode)))
        val vm = onCodeStep(server)

        vm.onEvent(ChangeEmailEvent.CodeChanged("000000"))
        vm.onEvent(ChangeEmailEvent.ConfirmClicked)
        runCurrent()

        assertEquals("", vm.uiState.value.code)
        assertEquals("That code isn't right. Check it, or send a new one.", vm.uiState.value.errorMessage)
        assertEquals(ChangeEmailStep.Code, vm.uiState.value.step)
    }

    @Test
    fun `an unfinished code is not sent`() = runTest(dispatcher) {
        val server = FakeProfileRepository()
        val vm = onCodeStep(server)

        vm.onEvent(ChangeEmailEvent.CodeChanged("123"))
        vm.onEvent(ChangeEmailEvent.ConfirmClicked)
        vm.onEvent(ChangeEmailEvent.CodeChanged("12a"))
        runCurrent()

        assertEquals(1, server.emailChangeCalls.size)
        assertEquals("123", vm.uiState.value.code)
    }

    @Test
    fun `resend waits out the countdown, then asks again with the same password`() = runTest(dispatcher) {
        val server = FakeProfileRepository()
        val vm = onCodeStep(server)

        vm.onEvent(ChangeEmailEvent.ResendClicked)
        runCurrent()
        assertEquals(1, server.emailChangeCalls.size)

        advanceTimeBy(60_001)
        assertTrue(vm.uiState.value.canResend)
        vm.onEvent(ChangeEmailEvent.ResendClicked)
        runCurrent()

        assertEquals("start amelia@new.co secret-pass", server.emailChangeCalls.last())
        assertEquals(2, server.emailChangeCalls.size)
        assertEquals(60, vm.uiState.value.secondsLeft)
    }

    @Test
    fun `back from the code returns to the address, still filled in, and back again leaves`() = runTest(dispatcher) {
        val vm = onCodeStep(FakeProfileRepository())

        vm.onEvent(ChangeEmailEvent.BackClicked)
        runCurrent()
        assertEquals(ChangeEmailStep.Address, vm.uiState.value.step)
        assertEquals(" amelia@new.co ", vm.uiState.value.newEmail)

        val effect = nextEffect(vm)
        vm.onEvent(ChangeEmailEvent.BackClicked)
        advanceUntilIdle()
        assertEquals(ChangeEmailEffect.NavigateBack, effect.await())
    }

    /** Starts listening before the event that emits, since effects are not replayed. */
    private fun TestScope.nextEffect(vm: ChangeEmailViewModel) =
        backgroundScope.async { vm.effects.first() }.also { runCurrent() }
}
