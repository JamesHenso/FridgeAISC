package com.fridgewise.app.feature.auth.signup

import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.SignUpError
import com.fridgewise.app.feature.auth.domain.model.SignUpField
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.usecase.SignUpUseCase
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase
import com.fridgewise.app.feature.auth.signup.SignUpFixtures.VALID_FORM
import com.fridgewise.app.feature.auth.signup.SignUpFixtures.VALID_REQUEST
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Test cases M1–M6 in docs/contracts/F02_SIGN_UP.md §7.3. */
@OptIn(ExperimentalCoroutinesApi::class)
class SignUpViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(repository: FakeSignUpAuthRepository) =
        SignUpViewModel(ValidateSignUpFormUseCase(), SignUpUseCase(repository))

    private fun SignUpViewModel.fillValidForm(withExplicitFridge: Boolean = true) {
        onNameChange(VALID_FORM.name)
        if (withExplicitFridge) {
            onFridgeNameChange(VALID_FORM.fridgeName)
        }
        onEmailChange(" NAM@example.com ")
        onPasswordChange(VALID_FORM.password)
        onAcceptedTermsChange(true)
    }

    @Test
    fun `M1 signed in goes through Submitting to Success`() =
        runTest(dispatcher) {
            val repository = FakeSignUpAuthRepository().apply { gate = CompletableDeferred() }
            val vm = viewModel(repository)
            vm.fillValidForm()

            vm.onSubmit()
            assertEquals(SubmitStatus.Submitting, vm.uiState.value.submitStatus)

            repository.gate!!.complete(Unit)
            advanceUntilIdle()

            assertEquals(SubmitStatus.Success, vm.uiState.value.submitStatus)
            assertEquals(VALID_REQUEST, repository.lastRequest)
            assertEquals(1, repository.ensureActiveFridgeCalls)

            vm.onSuccessHandled()
            assertEquals(SubmitStatus.Idle, vm.uiState.value.submitStatus)
        }

    @Test
    fun `streamlined 3-field submit auto-generates valid fridgeName for handle_new_user trigger`() =
        runTest(dispatcher) {
            val repository = FakeSignUpAuthRepository()
            val vm = viewModel(repository)
            vm.fillValidForm(withExplicitFridge = false)

            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(SubmitStatus.Success, vm.uiState.value.submitStatus)
            assertEquals(
                SignUpRequest(
                    name = VALID_FORM.name,
                    fridgeName = "Tủ lạnh của ${VALID_FORM.name}",
                    email = VALID_REQUEST.email,
                    password = VALID_REQUEST.password,
                ),
                repository.lastRequest,
            )
            assertEquals(1, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `M2 confirmation required shows email confirmation`() =
        runTest(dispatcher) {
            val repository =
                FakeSignUpAuthRepository(result = { SignUpOutcome.ConfirmationRequired("nam@example.com") })
            val vm = viewModel(repository)
            vm.fillValidForm()

            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(SubmitStatus.AwaitingEmailConfirmation("nam@example.com"), vm.uiState.value.submitStatus)
            assertEquals(0, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `M3 email already registered becomes an email field error`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeSignUpAuthRepository.failingWith(SignUpError.EmailAlreadyRegistered))
            vm.fillValidForm()

            vm.onSubmit()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(SubmitStatus.Idle, state.submitStatus)
            assertEquals(
                UiText.Resource(R.string.auth_signup_email_registered),
                state.fieldErrors[SignUpField.EMAIL],
            )
        }

    @Test
    fun `M4 network failure shows a retryable error and keeps the form`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeSignUpAuthRepository.failingWith(SignUpError.Network))
            vm.fillValidForm()

            vm.onSubmit()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(
                SubmitStatus.Failed(UiText.Resource(R.string.auth_signup_network_error)),
                state.submitStatus,
            )
            assertEquals(VALID_FORM.name, state.name)
            assertEquals(VALID_FORM.password, state.password)

            vm.onDismissError()
            assertEquals(SubmitStatus.Idle, vm.uiState.value.submitStatus)
        }

    @Test
    fun `unexpected exception maps to generic failure`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeSignUpAuthRepository.failing(IOException("boom")))
            vm.fillValidForm()

            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(
                SubmitStatus.Failed(UiText.Resource(R.string.auth_signup_unknown_error)),
                vm.uiState.value.submitStatus,
            )
        }

    @Test
    fun `M5 invalid form never calls the repository`() =
        runTest(dispatcher) {
            val repository = FakeSignUpAuthRepository()
            val vm = viewModel(repository)
            vm.fillValidForm()
            vm.onConfirmPasswordChange("khac-hoan-toan")

            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repository.signUpCalls)
            assertEquals(
                UiText.Resource(R.string.auth_signup_password_mismatch),
                vm.uiState.value.fieldErrors[SignUpField.CONFIRM_PASSWORD],
            )
        }

    @Test
    fun `M6 double submit calls the repository once`() =
        runTest(dispatcher) {
            val repository = FakeSignUpAuthRepository().apply { gate = CompletableDeferred() }
            val vm = viewModel(repository)
            vm.fillValidForm()

            vm.onSubmit()
            vm.onSubmit()
            advanceUntilIdle()
            repository.gate!!.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, repository.signUpCalls)
        }

    @Test
    fun `errors are hidden before first submit and revalidated after`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeSignUpAuthRepository())
            vm.onEmailChange("nam@")
            assertTrue(
                vm.uiState.value.fieldErrors
                    .isEmpty(),
            )

            vm.onSubmit()
            assertTrue(SignUpField.EMAIL in vm.uiState.value.fieldErrors)

            vm.onEmailChange("nam@example.com")
            assertFalse(SignUpField.EMAIL in vm.uiState.value.fieldErrors)
        }

    @Test
    fun `E6 submit requires acceptedTerms and defaults to false`() =
        runTest(dispatcher) {
            val repository = FakeSignUpAuthRepository()
            val vm = viewModel(repository)
            assertFalse(vm.uiState.value.acceptedTerms)
            assertFalse(vm.uiState.value.canSubmit)

            vm.onNameChange(VALID_FORM.name)
            vm.onEmailChange(VALID_FORM.email)
            vm.onPasswordChange(VALID_FORM.password)
            vm.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repository.signUpCalls)
            assertEquals(
                UiText.Resource(R.string.auth_signup_terms_required),
                vm.uiState.value.fieldErrors[SignUpField.TERMS],
            )

            vm.onAcceptedTermsChange(true)
            assertTrue(vm.uiState.value.canSubmit)
            assertFalse(SignUpField.TERMS in vm.uiState.value.fieldErrors)

            vm.onAcceptedTermsChange(false)
            assertFalse(vm.uiState.value.canSubmit)
        }
}
