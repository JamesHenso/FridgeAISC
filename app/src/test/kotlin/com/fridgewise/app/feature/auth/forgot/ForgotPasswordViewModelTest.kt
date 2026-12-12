package com.fridgewise.app.feature.auth.forgot

import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordError
import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordException
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ForgotPasswordViewModelTest {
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
    fun `initializes email only before user edits`() {
        val vm = ForgotPasswordViewModel(FakeForgotPasswordAuthRepository())
        vm.initializeEmail("  user@example.com ")
        assertEquals("user@example.com", vm.uiState.value.email)

        vm.onEmailChange("edited@example.com")
        vm.initializeEmail("other@example.com")
        assertEquals("edited@example.com", vm.uiState.value.email)
    }

    @Test
    fun `empty email is rejected without calling repository`() =
        runTest(dispatcher) {
            val repo = FakeForgotPasswordAuthRepository()
            val vm = ForgotPasswordViewModel(repo)

            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repo.resetCalls)
            assertEquals(UiText.Resource(R.string.auth_email_required), vm.uiState.value.emailError)
            assertEquals(ForgotPasswordStatus.Idle, vm.uiState.value.status)
        }

    @Test
    fun `invalid email is rejected without calling repository`() =
        runTest(dispatcher) {
            val repo = FakeForgotPasswordAuthRepository()
            val vm = ForgotPasswordViewModel(repo)
            vm.onEmailChange("not-an-email")

            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repo.resetCalls)
            assertEquals(UiText.Resource(R.string.auth_invalid_email), vm.uiState.value.emailError)
        }

    @Test
    fun `valid email sends reset link, starts 30s countdown, and allows resend after expiry`() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val repo = FakeForgotPasswordAuthRepository(gate = gate)
            val vm = ForgotPasswordViewModel(repo)
            vm.onEmailChange(" User@Example.com ")

            vm.onSubmit()
            assertEquals(ForgotPasswordStatus.Submitting, vm.uiState.value.status)

            // Double submit is ignored while submitting
            vm.onSubmit()

            gate.complete(Unit)
            runCurrent()

            assertEquals(1, repo.resetCalls)
            assertEquals("user@example.com", repo.lastEmail)
            assertEquals(
                ForgotPasswordStatus.Sent("user@example.com", 30),
                vm.uiState.value.status,
            )
            assertFalse(vm.uiState.value.canResend)

            // Resend ignored while countdown > 0
            vm.onResend()
            runCurrent()
            assertEquals(1, repo.resetCalls)

            // Advance 30 seconds
            advanceTimeBy(30_000L)
            runCurrent()

            assertEquals(
                ForgotPasswordStatus.Sent("user@example.com", 0),
                vm.uiState.value.status,
            )
            assertTrue(vm.uiState.value.canResend)

            // Resend succeeds and restarts countdown
            repo.gate = null
            vm.onResend()
            runCurrent()

            assertEquals(2, repo.resetCalls)
            assertEquals(
                ForgotPasswordStatus.Sent("user@example.com", 30),
                vm.uiState.value.status,
            )

            advanceUntilIdle()
        }

    @Test
    fun `maps repository errors cleanly`() =
        runTest(dispatcher) {
            val cases =
                listOf(
                    ForgotPasswordException(ForgotPasswordError.InvalidEmail) to
                        Pair(UiText.Resource(R.string.auth_invalid_email), null),
                    ForgotPasswordException(ForgotPasswordError.RateLimited) to
                        Pair(null, UiText.Resource(R.string.auth_forgot_rate_limited)),
                    ForgotPasswordException(ForgotPasswordError.Network) to
                        Pair(null, UiText.Resource(R.string.auth_forgot_network_error)),
                    ForgotPasswordException(ForgotPasswordError.ConfigurationError) to
                        Pair(null, UiText.Resource(R.string.auth_configuration_error)),
                    IOException("boom") to
                        Pair(null, UiText.Resource(R.string.auth_forgot_unknown_error)),
                )

            cases.forEach { (exception, expected) ->
                val vm = ForgotPasswordViewModel(FakeForgotPasswordAuthRepository(error = exception))
                vm.onEmailChange("user@example.com")
                vm.onSubmit()
                advanceUntilIdle()

                val state = vm.uiState.value
                assertEquals(ForgotPasswordStatus.Idle, state.status)
                assertEquals(expected.first, state.emailError)
                assertEquals(expected.second, state.errorMessage)
            }
        }

    @Test
    fun `editing email clears previous errors`() =
        runTest(dispatcher) {
            val vm = ForgotPasswordViewModel(FakeForgotPasswordAuthRepository())
            vm.onSubmit()
            assertEquals(UiText.Resource(R.string.auth_email_required), vm.uiState.value.emailError)

            vm.onEmailChange("a@b.co")
            assertNull(vm.uiState.value.emailError)
            assertNull(vm.uiState.value.errorMessage)
        }

    private class FakeForgotPasswordAuthRepository(
        var gate: CompletableDeferred<Unit>? = null,
        private val error: Exception? = null,
    ) : AuthRepository {
        override val sessionState: Flow<AuthSessionState> = flowOf(AuthSessionState.SignedOut)
        var resetCalls = 0
        var lastEmail: String? = null

        override suspend fun signIn(
            email: String,
            password: String,
        ) = Unit

        override suspend fun signInWithGoogle() = Unit

        override suspend fun signUp(request: SignUpRequest): SignUpOutcome = SignUpOutcome.SignedIn

        override suspend fun sendPasswordResetEmail(email: String) {
            resetCalls++
            lastEmail = email
            gate?.await()
            error?.let { throw it }
        }

        override suspend fun updatePassword(newPassword: String) = Unit

        override suspend fun ensureActiveFridge() = Unit

        override suspend fun signOut() = Unit
    }
}
