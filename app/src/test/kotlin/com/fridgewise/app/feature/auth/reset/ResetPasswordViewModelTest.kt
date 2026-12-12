package com.fridgewise.app.feature.auth.reset

import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordError
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordException
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase.Companion.MAX_PASSWORD_LENGTH
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase.Companion.MIN_PASSWORD_LENGTH
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ResetPasswordViewModelTest {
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
    fun `rejects short, overly long, or mismatched passwords without calling repository`() =
        runTest(dispatcher) {
            val repo = FakeResetPasswordAuthRepository()
            val vm = ResetPasswordViewModel(repo)

            vm.onPasswordChange("1234567")
            vm.onConfirmPasswordChange("different")
            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repo.updateCalls)
            assertEquals(
                UiText.Resource(R.string.auth_signup_password_too_short, listOf(MIN_PASSWORD_LENGTH)),
                vm.uiState.value.passwordError,
            )
            assertEquals(
                UiText.Resource(R.string.auth_signup_password_mismatch),
                vm.uiState.value.confirmPasswordError,
            )

            val longPassword = "a".repeat(MAX_PASSWORD_LENGTH + 1)
            vm.onPasswordChange(longPassword)
            vm.onConfirmPasswordChange(longPassword)
            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repo.updateCalls)
            assertEquals(
                UiText.Resource(R.string.auth_signup_password_too_long, listOf(MAX_PASSWORD_LENGTH)),
                vm.uiState.value.passwordError,
            )
            assertNull(vm.uiState.value.confirmPasswordError)
        }

    @Test
    fun `submits valid password intact, blocks double submit, and transitions to Success`() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val repo = FakeResetPasswordAuthRepository(gate = gate)
            val vm = ResetPasswordViewModel(repo)
            val rawPassword = " newPass123 "

            vm.onPasswordChange(rawPassword)
            vm.onConfirmPasswordChange(rawPassword)
            vm.onSubmit()
            assertEquals(ResetPasswordStatus.Submitting, vm.uiState.value.status)

            // Double submit is ignored while submitting
            vm.onSubmit()

            gate.complete(Unit)
            runCurrent()

            assertEquals(1, repo.updateCalls)
            assertEquals(rawPassword, repo.lastUpdatedPassword)
            assertEquals(ResetPasswordStatus.Success, vm.uiState.value.status)
            assertEquals("", vm.uiState.value.password)
            assertEquals("", vm.uiState.value.confirmPassword)
        }

    @Test
    fun `maps repository errors cleanly`() =
        runTest(dispatcher) {
            val cases =
                listOf(
                    ResetPasswordException(ResetPasswordError.SamePassword) to
                        Pair(UiText.Resource(R.string.auth_reset_same_password_error), null),
                    ResetPasswordException(ResetPasswordError.WeakPassword()) to
                        Pair(UiText.Resource(R.string.auth_signup_weak_password), null),
                    ResetPasswordException(ResetPasswordError.SessionExpired) to
                        Pair(null, UiText.Resource(R.string.auth_reset_session_expired_error)),
                    ResetPasswordException(ResetPasswordError.RateLimited) to
                        Pair(null, UiText.Resource(R.string.auth_forgot_rate_limited)),
                    ResetPasswordException(ResetPasswordError.Network) to
                        Pair(null, UiText.Resource(R.string.auth_forgot_network_error)),
                    ResetPasswordException(ResetPasswordError.ConfigurationError) to
                        Pair(null, UiText.Resource(R.string.auth_configuration_error)),
                    IOException("boom") to
                        Pair(null, UiText.Resource(R.string.auth_reset_unknown_error)),
                )

            cases.forEach { (exception, expected) ->
                val vm = ResetPasswordViewModel(FakeResetPasswordAuthRepository(error = exception))
                vm.onPasswordChange("newPassword123")
                vm.onConfirmPasswordChange("newPassword123")
                vm.onSubmit()
                advanceUntilIdle()

                val state = vm.uiState.value
                assertEquals(ResetPasswordStatus.Idle, state.status)
                assertEquals(expected.first, state.passwordError)
                assertEquals(expected.second, state.errorMessage)
            }
        }

    @Test
    fun `editing password fields clears previous errors`() =
        runTest(dispatcher) {
            val vm = ResetPasswordViewModel(FakeResetPasswordAuthRepository())
            vm.onPasswordChange("short")
            vm.onConfirmPasswordChange("other")
            vm.onSubmit()

            vm.onPasswordChange("newPassword123")
            assertNull(vm.uiState.value.passwordError)

            vm.onConfirmPasswordChange("newPassword123")
            assertNull(vm.uiState.value.confirmPasswordError)
            assertNull(vm.uiState.value.errorMessage)
        }

    @Test
    fun `beginAttempt preserves same attempt across recompositions and resets on new attempt or reset`() =
        runTest(dispatcher) {
            val vm = ResetPasswordViewModel(FakeResetPasswordAuthRepository())
            vm.beginAttempt(1L)
            vm.onPasswordChange("newPassword123")
            vm.onConfirmPasswordChange("newPassword123")

            // Same attempt id does not clear typed input (e.g. config change)
            vm.beginAttempt(1L)
            assertEquals("newPassword123", vm.uiState.value.password)

            vm.onSubmit()
            advanceUntilIdle()
            assertEquals(ResetPasswordStatus.Success, vm.uiState.value.status)

            // New attempt clears prior Success status
            vm.beginAttempt(2L)
            assertEquals(ResetPasswordStatus.Idle, vm.uiState.value.status)
            assertEquals("", vm.uiState.value.password)

            // Stale reset from an older attempt does not clear a newer active attempt
            vm.onPasswordChange("secret123")
            vm.onConfirmPasswordChange("secret123")
            vm.reset(expectedAttemptId = 1L)
            assertEquals("secret123", vm.uiState.value.password)

            // Matching reset clears typed plaintext passwords
            vm.reset(expectedAttemptId = 2L)
            assertEquals("", vm.uiState.value.password)
            assertEquals("", vm.uiState.value.confirmPassword)
            assertEquals(ResetPasswordStatus.Idle, vm.uiState.value.status)
        }

    private class FakeResetPasswordAuthRepository(
        var gate: CompletableDeferred<Unit>? = null,
        private val error: Exception? = null,
    ) : AuthRepository {
        override val sessionState: Flow<AuthSessionState> = flowOf(AuthSessionState.SignedOut)
        var updateCalls = 0
        var lastUpdatedPassword: String? = null

        override suspend fun signIn(
            email: String,
            password: String,
        ) = Unit

        override suspend fun signInWithGoogle() = Unit

        override suspend fun signUp(request: SignUpRequest): SignUpOutcome = SignUpOutcome.SignedIn

        override suspend fun sendPasswordResetEmail(email: String) = Unit

        override suspend fun updatePassword(newPassword: String) {
            updateCalls++
            lastUpdatedPassword = newPassword
            gate?.await()
            error?.let { throw it }
        }

        override suspend fun ensureActiveFridge() = Unit

        override suspend fun signOut() = Unit
    }
}
