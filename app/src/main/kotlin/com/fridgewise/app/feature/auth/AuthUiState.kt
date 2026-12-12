package com.fridgewise.app.feature.auth

import com.fridgewise.app.core.ui.UiText

sealed interface AuthUiState {
    data object Loading : AuthUiState

    data class SignedOut(
        val isSubmitting: Boolean = false,
        val errorMessage: UiText? = null,
        val emailError: UiText? = null,
        val passwordError: UiText? = null,
        val isRecoveryLinkError: Boolean = false,
    ) : AuthUiState

    data class Unavailable(
        val message: UiText,
    ) : AuthUiState

    data class Authenticated(
        val sessionId: String,
        val email: String,
        val errorMessage: UiText? = null,
    ) : AuthUiState

    data class PasswordRecovery(
        val sessionId: String,
        val email: String,
        val attemptId: Long = 0L,
        val isCancelling: Boolean = false,
        val errorMessage: UiText? = null,
    ) : AuthUiState
}
