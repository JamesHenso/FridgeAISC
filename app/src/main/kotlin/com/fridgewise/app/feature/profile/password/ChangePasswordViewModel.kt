package com.fridgewise.app.feature.profile.password

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ChangePasswordUiEffect {
    data object Saved : ChangePasswordUiEffect
}

@HiltViewModel
class ChangePasswordViewModel
    @Inject
    constructor(
        private val profileRepository: ProfileRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ChangePasswordUiState())
        val uiState: StateFlow<ChangePasswordUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<ChangePasswordUiEffect>(extraBufferCapacity = 2)
        val effects: SharedFlow<ChangePasswordUiEffect> = _effects.asSharedFlow()

        fun onCurrentPasswordChange(value: String) {
            _uiState.update { it.copy(currentPassword = value, currentError = null, errorMessage = null) }
        }

        fun onNewPasswordChange(value: String) {
            _uiState.update { it.copy(newPassword = value, newError = null, errorMessage = null) }
        }

        fun onConfirmPasswordChange(value: String) {
            _uiState.update { it.copy(confirmPassword = value, confirmError = null, errorMessage = null) }
        }

        fun submit() {
            val current = _uiState.value
            if (current.isSubmitting) return

            var currentError: UiText? = null
            var newError: UiText? = null
            var confirmError: UiText? = null

            if (current.currentPassword.isEmpty()) {
                currentError = UiText.Resource(R.string.password_change_required)
            }
            when {
                current.newPassword.length < MIN_PASSWORD_LENGTH -> {
                    newError =
                        UiText.Resource(
                            R.string.password_change_too_short,
                            listOf(MIN_PASSWORD_LENGTH),
                        )
                }

                current.newPassword.length > MAX_PASSWORD_LENGTH -> {
                    newError =
                        UiText.Resource(
                            R.string.password_change_too_long,
                            listOf(MAX_PASSWORD_LENGTH),
                        )
                }

                current.newPassword == current.currentPassword -> {
                    newError = UiText.Resource(R.string.password_change_same_as_current)
                }
            }
            if (current.confirmPassword != current.newPassword) {
                confirmError = UiText.Resource(R.string.password_change_mismatch)
            }

            if (currentError != null || newError != null || confirmError != null) {
                _uiState.update {
                    it.copy(
                        currentError = currentError,
                        newError = newError,
                        confirmError = confirmError,
                    )
                }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
                profileRepository
                    .changePassword(current.currentPassword, current.newPassword)
                    .onSuccess {
                        _effects.tryEmit(ChangePasswordUiEffect.Saved)
                    }.onFailure { error ->
                        _uiState.update { state ->
                            when (error) {
                                is ProfileError.WrongCurrentPassword -> {
                                    state.copy(
                                        isSubmitting = false,
                                        currentError =
                                            UiText.Resource(R.string.password_change_wrong_current),
                                    )
                                }

                                is ProfileError.WeakPassword -> {
                                    state.copy(
                                        isSubmitting = false,
                                        newError = UiText.Resource(R.string.password_change_weak),
                                    )
                                }

                                is ProfileError.SamePassword -> {
                                    state.copy(
                                        isSubmitting = false,
                                        newError =
                                            UiText.Resource(R.string.password_change_same_as_current),
                                    )
                                }

                                is ProfileError.RateLimited -> {
                                    state.copy(
                                        isSubmitting = false,
                                        errorMessage =
                                            UiText.Resource(R.string.password_change_rate_limited),
                                    )
                                }

                                is ProfileError.Unauthorized -> {
                                    state.copy(
                                        isSubmitting = false,
                                        errorMessage =
                                            UiText.Resource(R.string.account_error_session_expired),
                                    )
                                }

                                is ProfileError.Network -> {
                                    state.copy(
                                        isSubmitting = false,
                                        errorMessage = UiText.Resource(R.string.profile_error_network),
                                    )
                                }

                                else -> {
                                    state.copy(
                                        isSubmitting = false,
                                        errorMessage = UiText.Resource(R.string.profile_error_generic),
                                    )
                                }
                            }
                        }
                    }
            }
        }

        private companion object {
            const val MIN_PASSWORD_LENGTH = ValidateSignUpFormUseCase.MIN_PASSWORD_LENGTH
            const val MAX_PASSWORD_LENGTH = ValidateSignUpFormUseCase.MAX_PASSWORD_LENGTH
        }
    }
