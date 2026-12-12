package com.fridgewise.app.feature.auth.forgot

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.domain.usecase.AuthValidationError
import com.fridgewise.app.domain.usecase.ValidateAuthInputUseCase
import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordError
import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordException
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ForgotPasswordViewModel
    @Inject
    constructor(
        private val repository: AuthRepository,
        private val validator: ValidateAuthInputUseCase,
        savedStateHandle: SavedStateHandle?,
    ) : ViewModel() {
        internal constructor(
            repository: AuthRepository,
            validator: ValidateAuthInputUseCase = ValidateAuthInputUseCase(),
        ) : this(repository, validator, null)

        private val _uiState = MutableStateFlow(ForgotPasswordUiState())
        val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

        private var hasUserEditedEmail = false
        private var countdownJob: Job? = null

        init {
            val savedInitialEmail = savedStateHandle?.get<String>(ARG_INITIAL_EMAIL)
            if (!savedInitialEmail.isNullOrBlank()) {
                initializeEmail(savedInitialEmail)
            }
        }

        fun initializeEmail(initialEmail: String) {
            val trimmed = initialEmail.trim()
            if (!hasUserEditedEmail && trimmed.isNotEmpty() && _uiState.value.email.isBlank()) {
                _uiState.update { it.copy(email = trimmed) }
            }
        }

        fun onEmailChange(value: String) {
            hasUserEditedEmail = true
            _uiState.update { state ->
                if (state.isSubmitting) return@update state
                state.copy(email = value, emailError = null, errorMessage = null)
            }
        }

        fun onSubmit() {
            val current = _uiState.value
            if (current.isSubmitting) return

            val normalizedEmail = current.email.trim().lowercase()
            when (validator.validateEmail(normalizedEmail)) {
                AuthValidationError.EMPTY_FIELD -> {
                    _uiState.update {
                        it.copy(
                            emailError = UiText.Resource(R.string.auth_email_required),
                            errorMessage = null,
                        )
                    }
                    return
                }

                AuthValidationError.INVALID_EMAIL_FORMAT -> {
                    _uiState.update {
                        it.copy(
                            emailError = UiText.Resource(R.string.auth_invalid_email),
                            errorMessage = null,
                        )
                    }
                    return
                }

                null -> {
                    Unit
                }
            }

            sendReset(normalizedEmail)
        }

        fun onResend() {
            val sent = _uiState.value.status as? ForgotPasswordStatus.Sent ?: return
            if (sent.resendSecondsRemaining > 0) return
            sendReset(sent.email)
        }

        private fun sendReset(normalizedEmail: String) {
            countdownJob?.cancel()
            _uiState.update {
                it.copy(
                    email = normalizedEmail,
                    emailError = null,
                    errorMessage = null,
                    status = ForgotPasswordStatus.Submitting,
                )
            }

            viewModelScope.launch {
                try {
                    repository.sendPasswordResetEmail(normalizedEmail)
                    _uiState.update {
                        it.copy(
                            email = normalizedEmail,
                            status =
                                ForgotPasswordStatus.Sent(
                                    email = normalizedEmail,
                                    resendSecondsRemaining = ForgotPasswordStatus.DEFAULT_RESEND_SECONDS,
                                ),
                        )
                    }
                    startCountdown(normalizedEmail)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: ForgotPasswordException) {
                    _uiState.update { it.applyError(exception.error) }
                } catch (_: Exception) {
                    _uiState.update { it.applyError(ForgotPasswordError.Unknown) }
                }
            }
        }

        private fun startCountdown(email: String) {
            countdownJob?.cancel()
            countdownJob =
                viewModelScope.launch {
                    for (remaining in (ForgotPasswordStatus.DEFAULT_RESEND_SECONDS - 1) downTo 0) {
                        delay(COUNTDOWN_TICK_MS)
                        _uiState.update { state ->
                            val currentSent = state.status as? ForgotPasswordStatus.Sent ?: return@launch
                            if (currentSent.email != email) return@launch
                            state.copy(status = currentSent.copy(resendSecondsRemaining = remaining))
                        }
                    }
                }
        }

        private fun ForgotPasswordUiState.applyError(error: ForgotPasswordError): ForgotPasswordUiState =
            when (error) {
                ForgotPasswordError.InvalidEmail -> {
                    copy(
                        emailError = UiText.Resource(R.string.auth_invalid_email),
                        status = ForgotPasswordStatus.Idle,
                    )
                }

                ForgotPasswordError.ConfigurationError -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_configuration_error),
                        status = ForgotPasswordStatus.Idle,
                    )
                }

                ForgotPasswordError.RateLimited -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_forgot_rate_limited),
                        status = ForgotPasswordStatus.Idle,
                    )
                }

                ForgotPasswordError.Network -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_forgot_network_error),
                        status = ForgotPasswordStatus.Idle,
                    )
                }

                ForgotPasswordError.Unknown -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_forgot_unknown_error),
                        status = ForgotPasswordStatus.Idle,
                    )
                }
            }

        private companion object {
            const val ARG_INITIAL_EMAIL = "initialEmail"
            const val COUNTDOWN_TICK_MS = 1_000L
        }
    }
