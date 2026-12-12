package com.fridgewise.app.feature.auth.forgot

import com.fridgewise.app.core.ui.UiText

sealed interface ForgotPasswordStatus {
    data object Idle : ForgotPasswordStatus

    data object Submitting : ForgotPasswordStatus

    data class Sent(
        val email: String,
        val resendSecondsRemaining: Int = DEFAULT_RESEND_SECONDS,
    ) : ForgotPasswordStatus

    companion object {
        const val DEFAULT_RESEND_SECONDS = 30
    }
}

data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: UiText? = null,
    val errorMessage: UiText? = null,
    val status: ForgotPasswordStatus = ForgotPasswordStatus.Idle,
) {
    val isSubmitting: Boolean get() = status is ForgotPasswordStatus.Submitting
    val canResend: Boolean get() = (status as? ForgotPasswordStatus.Sent)?.resendSecondsRemaining == 0
}
