package com.fridgewise.app.feature.auth.signup

import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.SignUpField

data class SignUpUiState(
    val name: String = "",
    val fridgeName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String? = null,
    val acceptedTerms: Boolean = false,
    val isPasswordVisible: Boolean = false,
    val fieldErrors: Map<SignUpField, UiText> = emptyMap(),
    val submitStatus: SubmitStatus = SubmitStatus.Idle,
) {
    val isSubmitting: Boolean get() = submitStatus is SubmitStatus.Submitting
    val canSubmit: Boolean get() = acceptedTerms && !isSubmitting
}

sealed interface SubmitStatus {
    data object Idle : SubmitStatus

    data object Submitting : SubmitStatus

    /** One-off: the route navigates away, then calls [SignUpViewModel.onSuccessHandled]. */
    data object Success : SubmitStatus

    data class AwaitingEmailConfirmation(
        val email: String,
    ) : SubmitStatus

    data class Failed(
        val message: UiText,
    ) : SubmitStatus
}
