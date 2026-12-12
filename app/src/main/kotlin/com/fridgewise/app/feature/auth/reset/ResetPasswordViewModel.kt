package com.fridgewise.app.feature.auth.reset

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordError
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordException
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase.Companion.MAX_PASSWORD_LENGTH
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
class ResetPasswordViewModel
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ResetPasswordUiState())
        val uiState: StateFlow<ResetPasswordUiState> = _uiState.asStateFlow()
        private var activeAttemptId: Long? = null

        fun beginAttempt(attemptId: Long) {
            if (activeAttemptId != attemptId) {
                activeAttemptId = attemptId
                _uiState.value = ResetPasswordUiState()
            }
        }

        fun reset(expectedAttemptId: Long? = null) {
            if (expectedAttemptId != null && activeAttemptId != expectedAttemptId) return
            activeAttemptId = null
            _uiState.value = ResetPasswordUiState()
        }

        fun onPasswordChange(value: String) {
            _uiState.update { state ->
                if (state.isSubmitting || state.isSuccess) return@update state
                state.copy(password = value, passwordError = null, errorMessage = null)
            }
        }

        fun onConfirmPasswordChange(value: String) {
            _uiState.update { state ->
                if (state.isSubmitting || state.isSuccess) return@update state
                state.copy(confirmPassword = value, confirmPasswordError = null, errorMessage = null)
            }
        }

        fun onTogglePasswordVisibility() {
            _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
        }

        fun onToggleConfirmPasswordVisibility() {
            _uiState.update { it.copy(isConfirmPasswordVisible = !it.isConfirmPasswordVisible) }
        }

        fun onSubmit() {
            val current = _uiState.value
            if (current.isSubmitting || current.isSuccess) return

            val passwordError =
                when {
                    current.password.length < MIN_PASSWORD_LENGTH -> {
                        UiText.Resource(R.string.auth_signup_password_too_short, listOf(MIN_PASSWORD_LENGTH))
                    }

                    current.password.length > MAX_PASSWORD_LENGTH -> {
                        UiText.Resource(R.string.auth_signup_password_too_long, listOf(MAX_PASSWORD_LENGTH))
                    }

                    else -> {
                        null
                    }
                }
            val confirmError =
                if (current.confirmPassword != current.password) {
                    UiText.Resource(R.string.auth_signup_password_mismatch)
                } else {
                    null
                }

            if (passwordError != null || confirmError != null) {
                _uiState.update {
                    it.copy(
                        passwordError = passwordError,
                        confirmPasswordError = confirmError,
                        errorMessage = null,
                    )
                }
                return
            }

            _uiState.update {
                it.copy(
                    passwordError = null,
                    confirmPasswordError = null,
                    errorMessage = null,
                    status = ResetPasswordStatus.Submitting,
                )
            }

            viewModelScope.launch {
                try {
                    repository.updatePassword(current.password)
                    _uiState.update {
                        it.copy(
                            password = "",
                            confirmPassword = "",
                            status = ResetPasswordStatus.Success,
                        )
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: ResetPasswordException) {
                    _uiState.update { it.applyError(exception.error) }
                } catch (_: Exception) {
                    _uiState.update { it.applyError(ResetPasswordError.Unknown) }
                }
            }
        }

        private fun ResetPasswordUiState.applyError(error: ResetPasswordError): ResetPasswordUiState =
            when (error) {
                ResetPasswordError.ConfigurationError -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_configuration_error),
                        status = ResetPasswordStatus.Idle,
                    )
                }

                ResetPasswordError.SessionExpired -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_reset_session_expired_error),
                        status = ResetPasswordStatus.Idle,
                    )
                }

                ResetPasswordError.SamePassword -> {
                    copy(
                        passwordError = UiText.Resource(R.string.auth_reset_same_password_error),
                        status = ResetPasswordStatus.Idle,
                    )
                }

                is ResetPasswordError.WeakPassword -> {
                    copy(
                        passwordError = UiText.Resource(R.string.auth_signup_weak_password),
                        status = ResetPasswordStatus.Idle,
                    )
                }

                ResetPasswordError.RateLimited -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_forgot_rate_limited),
                        status = ResetPasswordStatus.Idle,
                    )
                }

                ResetPasswordError.Network -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_forgot_network_error),
                        status = ResetPasswordStatus.Idle,
                    )
                }

                ResetPasswordError.Unknown -> {
                    copy(
                        errorMessage = UiText.Resource(R.string.auth_reset_unknown_error),
                        status = ResetPasswordStatus.Idle,
                    )
                }
            }
    }
