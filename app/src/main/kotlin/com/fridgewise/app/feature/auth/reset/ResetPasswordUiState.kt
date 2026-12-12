package com.fridgewise.app.feature.auth.reset

import com.fridgewise.app.core.ui.UiText

sealed interface ResetPasswordStatus {
    data object Idle : ResetPasswordStatus

    data object Submitting : ResetPasswordStatus

    data object Success : ResetPasswordStatus
}

data class ResetPasswordUiState(
    val password: String = "",
    val confirmPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
    val passwordError: UiText? = null,
    val confirmPasswordError: UiText? = null,
    val errorMessage: UiText? = null,
    val status: ResetPasswordStatus = ResetPasswordStatus.Idle,
) {
    val isSubmitting: Boolean get() = status is ResetPasswordStatus.Submitting
    val isSuccess: Boolean get() = status is ResetPasswordStatus.Success
}
