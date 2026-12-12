package com.fridgewise.app.domain.usecase

import javax.inject.Inject

enum class AuthValidationError {
    EMPTY_FIELD,
    INVALID_EMAIL_FORMAT,
}

data class SignInValidationResult(
    val emailError: AuthValidationError? = null,
    val passwordError: AuthValidationError? = null,
) {
    val isValid: Boolean
        get() = emailError == null && passwordError == null
}

class ValidateAuthInputUseCase
    @Inject
    constructor() {
        fun validateEmail(email: String): AuthValidationError? {
            val trimmed = email.trim()
            if (trimmed.isEmpty()) return AuthValidationError.EMPTY_FIELD
            if (!EMAIL_REGEX.matches(trimmed)) return AuthValidationError.INVALID_EMAIL_FORMAT
            return null
        }

        fun validatePassword(password: String): AuthValidationError? =
            if (password.isBlank()) AuthValidationError.EMPTY_FIELD else null

        fun validateSignIn(
            email: String,
            password: String,
        ): SignInValidationResult =
            SignInValidationResult(
                emailError = validateEmail(email),
                passwordError = validatePassword(password),
            )

        companion object {
            private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
        }
    }
