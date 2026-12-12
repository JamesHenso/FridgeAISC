package com.fridgewise.app.feature.auth.signup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.SignUpError
import com.fridgewise.app.feature.auth.domain.model.SignUpException
import com.fridgewise.app.feature.auth.domain.model.SignUpField
import com.fridgewise.app.feature.auth.domain.model.SignUpFieldError
import com.fridgewise.app.feature.auth.domain.model.SignUpForm
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.usecase.SignUpUseCase
import com.fridgewise.app.feature.auth.domain.usecase.SignUpValidationResult
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase.Companion.MAX_PASSWORD_LENGTH
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase.Companion.MAX_TEXT_LENGTH
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase.Companion.MIN_PASSWORD_LENGTH
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignUpViewModel
    @Inject
    constructor(
        private val validateForm: ValidateSignUpFormUseCase,
        private val signUp: SignUpUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(SignUpUiState())
        val uiState: StateFlow<SignUpUiState> = _uiState.asStateFlow()

        /** Errors show only after the first submit, then re-validate while the user edits. */
        private var hasSubmitted = false

        fun onNameChange(value: String) = edit { copy(name = value) }

        fun onFridgeNameChange(value: String) = edit { copy(fridgeName = value) }

        fun onEmailChange(value: String) = edit { copy(email = value) }

        fun onPasswordChange(value: String) = edit { copy(password = value) }

        fun onConfirmPasswordChange(value: String?) = edit { copy(confirmPassword = value) }

        fun onAcceptedTermsChange(value: Boolean) = edit { copy(acceptedTerms = value) }

        fun onTogglePasswordVisibility() {
            _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
        }

        fun onDismissError() {
            _uiState.update { state ->
                if (state.submitStatus is SubmitStatus.Failed) state.copy(submitStatus = SubmitStatus.Idle) else state
            }
        }

        fun onSuccessHandled() {
            _uiState.update { it.copy(submitStatus = SubmitStatus.Idle) }
        }

        fun onSubmit() {
            val current = _uiState.value
            if (current.isSubmitting) return
            hasSubmitted = true

            when (val result = validateForm(current.toForm())) {
                is SignUpValidationResult.Invalid -> {
                    _uiState.update {
                        it.copy(fieldErrors = result.errors.toMessages(), submitStatus = SubmitStatus.Idle)
                    }
                }

                is SignUpValidationResult.Valid -> {
                    _uiState.update { it.copy(fieldErrors = emptyMap(), submitStatus = SubmitStatus.Submitting) }
                    viewModelScope.launch {
                        try {
                            val outcome = signUp(result.request)
                            _uiState.update { it.copy(submitStatus = outcome.toStatus()) }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: SignUpException) {
                            _uiState.update { it.applyError(exception.error) }
                        } catch (_: Exception) {
                            _uiState.update { it.applyError(SignUpError.Unknown) }
                        }
                    }
                }
            }
        }

        private fun edit(transform: SignUpUiState.() -> SignUpUiState) {
            _uiState.update { state ->
                if (state.isSubmitting) return@update state
                val edited = state.transform()
                if (!hasSubmitted) return@update edited
                val errors =
                    when (val result = validateForm(edited.toForm())) {
                        is SignUpValidationResult.Invalid -> result.errors.toMessages()
                        is SignUpValidationResult.Valid -> emptyMap()
                    }
                edited.copy(fieldErrors = errors)
            }
        }

        private fun SignUpUiState.toForm() =
            SignUpForm(
                name = name,
                fridgeName = fridgeName,
                email = email,
                password = password,
                confirmPassword = confirmPassword,
                acceptedTerms = acceptedTerms,
            )

        private fun SignUpOutcome.toStatus(): SubmitStatus =
            when (this) {
                SignUpOutcome.SignedIn -> SubmitStatus.Success
                is SignUpOutcome.ConfirmationRequired -> SubmitStatus.AwaitingEmailConfirmation(email)
            }

        private fun SignUpUiState.applyError(error: SignUpError): SignUpUiState =
            when (error) {
                SignUpError.EmailAlreadyRegistered -> {
                    withFieldError(
                        SignUpField.EMAIL,
                        UiText.Resource(R.string.auth_signup_email_registered),
                    )
                }

                SignUpError.InvalidEmail -> {
                    withFieldError(
                        SignUpField.EMAIL,
                        UiText.Resource(R.string.auth_signup_invalid_email),
                    )
                }

                is SignUpError.WeakPassword -> {
                    withFieldError(
                        SignUpField.PASSWORD,
                        UiText.Resource(R.string.auth_signup_weak_password),
                    )
                }

                SignUpError.RateLimited -> {
                    copy(
                        submitStatus =
                            SubmitStatus.Failed(UiText.Resource(R.string.auth_signup_rate_limited)),
                    )
                }

                SignUpError.SignUpDisabled -> {
                    copy(
                        submitStatus =
                            SubmitStatus.Failed(UiText.Resource(R.string.auth_signup_disabled)),
                    )
                }

                SignUpError.Network -> {
                    copy(
                        submitStatus =
                            SubmitStatus.Failed(UiText.Resource(R.string.auth_signup_network_error)),
                    )
                }

                SignUpError.Unknown -> {
                    copy(
                        submitStatus =
                            SubmitStatus.Failed(UiText.Resource(R.string.auth_signup_unknown_error)),
                    )
                }
            }

        private fun SignUpUiState.withFieldError(
            field: SignUpField,
            message: UiText,
        ) = copy(fieldErrors = fieldErrors + (field to message), submitStatus = SubmitStatus.Idle)

        private fun Map<SignUpField, SignUpFieldError>.toMessages(): Map<SignUpField, UiText> =
            mapValues { (field, error) -> message(field, error) }

        private fun message(
            field: SignUpField,
            error: SignUpFieldError,
        ): UiText =
            when (error) {
                SignUpFieldError.REQUIRED -> {
                    val res =
                        if (field == SignUpField.NAME) {
                            R.string.auth_signup_name_required
                        } else {
                            R.string.auth_signup_fridge_required
                        }
                    UiText.Resource(res)
                }

                SignUpFieldError.TOO_LONG -> {
                    val res =
                        if (field == SignUpField.NAME) {
                            R.string.auth_signup_name_too_long
                        } else {
                            R.string.auth_signup_fridge_too_long
                        }
                    UiText.Resource(res, listOf(MAX_TEXT_LENGTH))
                }

                SignUpFieldError.INVALID_EMAIL -> {
                    UiText.Resource(R.string.auth_signup_invalid_email)
                }

                SignUpFieldError.PASSWORD_TOO_SHORT -> {
                    UiText.Resource(R.string.auth_signup_password_too_short, listOf(MIN_PASSWORD_LENGTH))
                }

                SignUpFieldError.PASSWORD_TOO_LONG -> {
                    UiText.Resource(R.string.auth_signup_password_too_long, listOf(MAX_PASSWORD_LENGTH))
                }

                SignUpFieldError.PASSWORD_MISMATCH -> {
                    UiText.Resource(R.string.auth_signup_password_mismatch)
                }

                SignUpFieldError.TERMS_NOT_ACCEPTED -> {
                    UiText.Resource(R.string.auth_signup_terms_required)
                }
            }
    }
