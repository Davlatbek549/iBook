package com.example.dz

import com.example.dz.core.auth.SessionEnded
import com.example.dz.domain.repository.AuthRepository
import com.example.dz.domain.usecase.auth.LoginUseCase
import com.example.dz.domain.usecase.auth.SignInWithGoogleUseCase
import com.example.dz.presentation.auth.login.LoginEvent
import com.example.dz.presentation.auth.login.LoginViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A session the server would not renew: the news waits until the app takes the reader to sign-in,
 * and sign-in says why they are there.
 */
class SessionEndedTest {

    @Test
    fun `an ended session waits until it is taken`() {
        val sessionEnded = SessionEnded()
        assertNull(sessionEnded.pending.value)

        sessionEnded.report("ada@example.com")
        val ending = sessionEnded.pending.value
        assertEquals("ada@example.com", ending?.email)

        sessionEnded.consume(ending!!)
        assertNull(sessionEnded.pending.value)
    }

    @Test
    fun `taking an older ending leaves a newer one waiting`() {
        val sessionEnded = SessionEnded()
        sessionEnded.report("ada@example.com")
        val older = sessionEnded.pending.value!!
        sessionEnded.report("grace@example.com")

        sessionEnded.consume(older)

        assertEquals("grace@example.com", sessionEnded.pending.value?.email)
    }

    /** These tests only open the screen; nothing is ever sent. */
    private object UnusedAuthRepository : AuthRepository {
        override suspend fun login(email: String, password: String) = error("unused")
        override suspend fun signUp(name: String, email: String, password: String) = error("unused")
        override suspend fun signInWithGoogle(idToken: String) = error("unused")
        override suspend fun verifyEmail(email: String, code: String) = error("unused")
        override suspend fun resendVerificationCode(email: String) = error("unused")
        override suspend fun requestPasswordReset(email: String) = error("unused")
        override suspend fun resetPassword(email: String, code: String, newPassword: String) = error("unused")
        override suspend fun logout() = error("unused")
        override suspend fun deleteAccount() = error("unused")
        override suspend fun getCurrentUser() = error("unused")
    }

    private fun signIn(email: String = "", passwordJustReset: Boolean = false, sessionEnded: Boolean = false) =
        LoginViewModel(
            email = email,
            passwordJustReset = passwordJustReset,
            sessionEnded = sessionEnded,
            login = LoginUseCase(UnusedAuthRepository),
            signInWithGoogle = SignInWithGoogleUseCase(UnusedAuthRepository),
        )

    @Test
    fun `sign-in after an ended session says so, with the address filled in`() {
        val state = signIn(email = "ada@example.com", sessionEnded = true).uiState.value

        assertTrue(state.sessionEnded)
        assertEquals("ada@example.com", state.email)
    }

    @Test
    fun `editing the address puts the ended-session notice away`() {
        val viewModel = signIn(email = "ada@example.com", sessionEnded = true)

        viewModel.onEvent(LoginEvent.EmailChanged("someone@example.com"))

        assertFalse(viewModel.uiState.value.sessionEnded)
    }

    @Test
    fun `a finished password reset is the notice shown, not the session it ended`() {
        val state = signIn(email = "ada@example.com", passwordJustReset = true, sessionEnded = true).uiState.value

        assertTrue(state.passwordJustReset)
        assertFalse(state.sessionEnded)
    }
}
