package com.fridgewise.app.feature.auth

import com.fridgewise.app.R
import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `restores an authenticated session and ensures default fridge once`() =
        runTest(dispatcher) {
            val repository =
                FakeAuthRepository(AuthSessionState.Authenticated("user-1", "user@example.com"))
            val viewModel = AuthViewModel(repository)

            advanceUntilIdle()

            assertEquals(
                AuthUiState.Authenticated("user-1", "user@example.com"),
                viewModel.uiState.value,
            )
            assertEquals(1, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `rejects invalid email without calling Supabase`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signIn("not-an-email", "123456")
            advanceUntilIdle()

            val state = viewModel.uiState.value as AuthUiState.SignedOut
            assertEquals(UiText.Resource(R.string.auth_invalid_email), state.errorMessage)
            assertEquals(UiText.Resource(R.string.auth_invalid_email), state.emailError)
            assertNull(state.passwordError)
            assertFalse(repository.signInCalled)
        }

    @Test
    fun `clearFieldError clears targeted field errors`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signIn("bad-email", "123")
            val invalid = viewModel.uiState.value as AuthUiState.SignedOut
            assertEquals(UiText.Resource(R.string.auth_invalid_email), invalid.emailError)
            assertEquals(
                UiText.Resource(R.string.auth_password_too_short, listOf(AuthViewModel.MIN_PASSWORD_LENGTH)),
                invalid.passwordError,
            )

            viewModel.clearFieldError(clearEmail = true)
            val afterEmailEdit = viewModel.uiState.value as AuthUiState.SignedOut
            assertNull(afterEmailEdit.emailError)
            assertEquals(
                UiText.Resource(R.string.auth_password_too_short, listOf(AuthViewModel.MIN_PASSWORD_LENGTH)),
                afterEmailEdit.passwordError,
            )

            viewModel.clearFieldError(clearPassword = true)
            val afterPasswordEdit = viewModel.uiState.value as AuthUiState.SignedOut
            assertNull(afterPasswordEdit.passwordError)
            assertNull(afterPasswordEdit.errorMessage)
        }

    @Test
    fun `rejects blank six-space password without calling Supabase`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signIn("user@example.com", "      ")
            advanceUntilIdle()

            val state = viewModel.uiState.value as AuthUiState.SignedOut
            assertEquals(
                UiText.Resource(R.string.auth_password_too_short, listOf(AuthViewModel.MIN_PASSWORD_LENGTH)),
                state.errorMessage,
            )
            assertFalse(repository.signInCalled)
        }

    @Test
    fun `ignores sign in actions when not signed out`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository(AuthSessionState.Loading)
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signIn("user@example.com", "123456")
            viewModel.signInWithGoogle()
            advanceUntilIdle()

            assertEquals(AuthUiState.Loading, viewModel.uiState.value)
            assertFalse(repository.signInCalled)
            assertEquals(0, repository.googleSignInCalls)
        }

    @Test
    fun `signs in and exposes authenticated state`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signIn(" user@example.com ", "123456")
            advanceUntilIdle()

            assertTrue(repository.signInCalled)
            assertEquals("user@example.com", repository.email)
            assertEquals(
                AuthUiState.Authenticated("user-1", "user@example.com"),
                viewModel.uiState.value,
            )
            assertEquals(1, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `cancels in-flight ensureActiveFridge when signing out`() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val repository =
                FakeAuthRepository(
                    initialState = AuthSessionState.Authenticated("user-1", "user@example.com"),
                    ensureFridgeGate = gate,
                )
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            assertEquals(1, repository.ensureActiveFridgeCalls)
            assertFalse(repository.ensureActiveFridgeCancelled)

            viewModel.signOut()
            advanceUntilIdle()

            assertTrue(repository.ensureActiveFridgeCancelled)
            assertEquals(AuthUiState.SignedOut(), viewModel.uiState.value)
        }

    @Test
    fun `signs in with Google and delegates to repository`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signInWithGoogle()
            advanceUntilIdle()

            assertEquals(1, repository.googleSignInCalls)
            assertFalse((viewModel.uiState.value as? AuthUiState.SignedOut)?.isSubmitting == true)
        }

    @Test
    fun `cancelled Google sign in clears loading without error`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository(googleError = IllegalStateException("User cancelled OAuth"))
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signInWithGoogle()
            advanceUntilIdle()

            val state = viewModel.uiState.value as AuthUiState.SignedOut
            assertFalse(state.isSubmitting)
            assertNull(state.errorMessage)
        }

    @Test
    fun `failed Google sign in shows error message`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository(googleError = IllegalStateException("network failure"))
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signInWithGoogle()
            advanceUntilIdle()

            val state = viewModel.uiState.value as AuthUiState.SignedOut
            assertFalse(state.isSubmitting)
            assertEquals(UiText.Resource(R.string.auth_google_sign_in_error), state.errorMessage)
        }

    @Test
    fun `OAuth deeplink callback error surfaces Google sign in error`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val coordinator = OAuthDeeplinkCoordinator()
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            coordinator.onCallbackError(IllegalStateException("PKCE exchange failed"))
            advanceUntilIdle()

            val state = viewModel.uiState.value as AuthUiState.SignedOut
            assertFalse(state.isSubmitting)
            assertEquals(UiText.Resource(R.string.auth_google_sign_in_error), state.errorMessage)
        }

    @Test
    fun `configuration error is exposed as unavailable`() =
        runTest(dispatcher) {
            val viewModel =
                AuthViewModel(
                    FakeAuthRepository(AuthSessionState.ConfigurationError),
                )

            advanceUntilIdle()

            assertEquals(
                AuthUiState.Unavailable(UiText.Resource(R.string.auth_configuration_error)),
                viewModel.uiState.value,
            )
        }

    @Test
    fun `sign out failure is not swallowed`() =
        runTest(dispatcher) {
            val repository =
                FakeAuthRepository(
                    AuthSessionState.Authenticated("user-1", "user@example.com"),
                    failSignOut = true,
                )
            val viewModel = AuthViewModel(repository)
            advanceUntilIdle()

            viewModel.signOut()
            advanceUntilIdle()

            val state = viewModel.uiState.value as AuthUiState.Authenticated
            assertEquals(UiText.Resource(R.string.auth_sign_out_error), state.errorMessage)
        }

    @Test
    fun `password recovery deeplink stays Loading during exchange then routes Ready session to PasswordRecovery`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository(AuthSessionState.SignedOut)
            val coordinator = OAuthDeeplinkCoordinator()
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            val attemptId = coordinator.onPasswordRecoveryStarted()
            advanceUntilIdle()
            assertEquals(AuthUiState.Loading, viewModel.uiState.value)

            repository.emitSession(AuthSessionState.Authenticated("normal-user", "normal@example.com"))
            coordinator.onPasswordRecoveryReady(attemptId)
            advanceUntilIdle()
            assertEquals(AuthUiState.Loading, viewModel.uiState.value)
            assertEquals(0, repository.ensureActiveFridgeCalls)

            repository.emitSession(AuthSessionState.Authenticated("user-1", "user@example.com", isRecovery = true))
            advanceUntilIdle()
            assertEquals(
                AuthUiState.PasswordRecovery("user-1", "user@example.com", attemptId = attemptId),
                viewModel.uiState.value,
            )
            assertEquals(0, repository.ensureActiveFridgeCalls)

            viewModel.completePasswordRecovery()
            advanceUntilIdle()
            assertEquals(AuthUiState.SignedOut(), viewModel.uiState.value)
            assertEquals(1, repository.signOutCalls)
            assertEquals(0, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `already signed in user stays Loading during exchange and sees error if recovery fails`() =
        runTest(dispatcher) {
            val repository =
                FakeAuthRepository(AuthSessionState.Authenticated("user-1", "user@example.com"))
            val coordinator = OAuthDeeplinkCoordinator()
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()
            assertEquals(1, repository.ensureActiveFridgeCalls)

            val attemptId = coordinator.onPasswordRecoveryStarted()
            advanceUntilIdle()
            assertEquals(AuthUiState.Loading, viewModel.uiState.value)

            coordinator.onPasswordRecoveryError(IllegalStateException("invalid_code"), attemptId)
            advanceUntilIdle()
            assertEquals(
                AuthUiState.Authenticated(
                    sessionId = "user-1",
                    email = "user@example.com",
                    errorMessage = UiText.Resource(R.string.auth_reset_link_invalid_error),
                ),
                viewModel.uiState.value,
            )
        }

    @Test
    fun `cancelling password recovery guards concurrent calls, clears banner error, and signs out cleanly`() =
        runTest(dispatcher) {
            val signOutGate = CompletableDeferred<Unit>()
            val repository =
                FakeAuthRepository(
                    initialState = AuthSessionState.Authenticated("user-1", "user@example.com", isRecovery = true),
                    signOutGate = signOutGate,
                )
            val coordinator = OAuthDeeplinkCoordinator()
            val attemptId = coordinator.onPasswordRecoveryStarted()
            coordinator.onPasswordRecoveryReady(attemptId)
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            assertEquals(
                AuthUiState.PasswordRecovery("user-1", "user@example.com", attemptId = attemptId),
                viewModel.uiState.value,
            )

            viewModel.cancelPasswordRecovery()
            viewModel.cancelPasswordRecovery()
            val cancellingState = viewModel.uiState.value as AuthUiState.PasswordRecovery
            assertTrue(cancellingState.isCancelling)

            signOutGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, repository.signOutCalls)
            assertEquals(AuthUiState.SignedOut(), viewModel.uiState.value)
        }

    @Test
    fun `failed cancelPasswordRecovery surfaces error that clears via clearPasswordRecoveryBannerError`() =
        runTest(dispatcher) {
            val repository =
                FakeAuthRepository(
                    initialState = AuthSessionState.Authenticated("user-1", "user@example.com", isRecovery = true),
                    failSignOut = true,
                )
            val coordinator = OAuthDeeplinkCoordinator()
            val attemptId = coordinator.onPasswordRecoveryStarted()
            coordinator.onPasswordRecoveryReady(attemptId)
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            viewModel.cancelPasswordRecovery()
            advanceUntilIdle()

            val failed = viewModel.uiState.value as AuthUiState.PasswordRecovery
            assertFalse(failed.isCancelling)
            assertEquals(UiText.Resource(R.string.auth_sign_out_error), failed.errorMessage)

            viewModel.clearPasswordRecoveryBannerError()
            val cleared = viewModel.uiState.value as AuthUiState.PasswordRecovery
            assertNull(cleared.errorMessage)
        }

    @Test
    fun `recovery deeplink error surfaces message and does not clobber subsequent signIn`() =
        runTest(dispatcher) {
            val googleGate = CompletableDeferred<Unit>()
            val repository = FakeAuthRepository(AuthSessionState.SignedOut, googleGate = googleGate)
            val coordinator = OAuthDeeplinkCoordinator()
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            val attemptId = coordinator.onPasswordRecoveryStarted()
            coordinator.onPasswordRecoveryError(IllegalStateException("otp_expired"), attemptId)
            advanceUntilIdle()

            val failed = viewModel.uiState.value as AuthUiState.SignedOut
            assertTrue(failed.isRecoveryLinkError)
            assertEquals(UiText.Resource(R.string.auth_reset_link_invalid_error), failed.errorMessage)

            // Submitting invalid sign-in directly from recovery-failed state must keep validation errors
            viewModel.signIn("not-an-email", "123")
            advanceUntilIdle()
            val validationState = viewModel.uiState.value as AuthUiState.SignedOut
            assertFalse(validationState.isRecoveryLinkError)
            assertEquals(UiText.Resource(R.string.auth_invalid_email), validationState.emailError)
            assertEquals(
                UiText.Resource(R.string.auth_password_too_short, listOf(AuthViewModel.MIN_PASSWORD_LENGTH)),
                validationState.passwordError,
            )

            // Re-trigger recovery error then launch Google sign-in: isSubmitting must remain true while in-flight
            coordinator.onPasswordRecoveryError(IllegalStateException("otp_expired"))
            advanceUntilIdle()
            viewModel.signInWithGoogle()
            dispatcher.scheduler.runCurrent()
            val submittingState = viewModel.uiState.value as AuthUiState.SignedOut
            assertTrue(submittingState.isSubmitting)

            googleGate.complete(Unit)
            advanceUntilIdle()
            val afterGoogle = viewModel.uiState.value as AuthUiState.SignedOut
            assertFalse(afterGoogle.isSubmitting)
        }

    @Test
    fun `clearAuthenticatedError resets recovery link failure so subsequent link errors surface`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository(AuthSessionState.Authenticated("user-1", "user@example.com"))
            val coordinator = OAuthDeeplinkCoordinator()
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            val firstAttempt = coordinator.onPasswordRecoveryStarted()
            coordinator.onPasswordRecoveryError(IllegalStateException("otp_expired"), firstAttempt)
            advanceUntilIdle()
            val firstErrorState = viewModel.uiState.value as AuthUiState.Authenticated
            assertEquals(UiText.Resource(R.string.auth_reset_link_invalid_error), firstErrorState.errorMessage)

            viewModel.clearAuthenticatedError()
            advanceUntilIdle()
            val cleared = viewModel.uiState.value as AuthUiState.Authenticated
            assertNull(cleared.errorMessage)
            assertEquals(
                com.fridgewise.app.core.network.PasswordRecoveryDeeplinkState.Idle,
                coordinator.passwordRecoveryState.value,
            )

            val secondAttempt = coordinator.onPasswordRecoveryStarted()
            coordinator.onPasswordRecoveryError(IllegalStateException("otp_expired"), secondAttempt)
            advanceUntilIdle()
            val secondErrorState = viewModel.uiState.value as AuthUiState.Authenticated
            assertEquals(UiText.Resource(R.string.auth_reset_link_invalid_error), secondErrorState.errorMessage)
        }

    @Test
    fun `clearAuthenticatedError ignores recovery failure when signed out`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository(AuthSessionState.SignedOut)
            val coordinator = OAuthDeeplinkCoordinator()
            val viewModel = AuthViewModel(repository, oauthDeeplinkCoordinator = coordinator)
            advanceUntilIdle()

            val attempt = coordinator.onPasswordRecoveryStarted()
            coordinator.onPasswordRecoveryError(IllegalStateException("otp_expired"), attempt)
            advanceUntilIdle()

            viewModel.clearAuthenticatedError()
            advanceUntilIdle()
            val signedOut = viewModel.uiState.value as AuthUiState.SignedOut
            assertTrue(signedOut.isRecoveryLinkError)
            assertEquals(UiText.Resource(R.string.auth_reset_link_invalid_error), signedOut.errorMessage)
        }

    private class FakeAuthRepository(
        initialState: AuthSessionState = AuthSessionState.SignedOut,
        private val failSignOut: Boolean = false,
        private val googleError: Exception? = null,
        private val googleGate: CompletableDeferred<Unit>? = null,
        private val signOutGate: CompletableDeferred<Unit>? = null,
        private val ensureFridgeGate: CompletableDeferred<Unit>? = null,
    ) : AuthRepository {
        private val state = MutableStateFlow(initialState)
        override val sessionState: Flow<AuthSessionState> = state
        var signInCalled = false
        var googleSignInCalls = 0
        var signOutCalls = 0
        var ensureActiveFridgeCalls = 0
        var ensureActiveFridgeCancelled = false
        var email: String? = null

        fun emitSession(next: AuthSessionState) {
            state.value = next
        }

        override suspend fun signIn(
            email: String,
            password: String,
        ) {
            signInCalled = true
            this.email = email
            state.value = AuthSessionState.Authenticated("user-1", email)
        }

        override suspend fun signInWithGoogle() {
            googleSignInCalls++
            googleGate?.await()
            googleError?.let { throw it }
        }

        override suspend fun signUp(request: SignUpRequest): SignUpOutcome = SignUpOutcome.SignedIn

        override suspend fun sendPasswordResetEmail(email: String) = Unit

        override suspend fun updatePassword(newPassword: String) = Unit

        override suspend fun ensureActiveFridge() {
            ensureActiveFridgeCalls++
            if (ensureFridgeGate != null) {
                try {
                    ensureFridgeGate.await()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    ensureActiveFridgeCancelled = true
                    throw cancelled
                }
            }
        }

        override suspend fun signOut() {
            signOutCalls++
            signOutGate?.await()
            if (failSignOut) throw IllegalStateException("Expected test failure")
            state.value = AuthSessionState.SignedOut
        }
    }
}
