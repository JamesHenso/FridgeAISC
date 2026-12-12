package com.fridgewise.app.feature.auth.domain.model

sealed interface ForgotPasswordError {
    data object ConfigurationError : ForgotPasswordError

    data object InvalidEmail : ForgotPasswordError

    data object RateLimited : ForgotPasswordError

    data object Network : ForgotPasswordError

    data object Unknown : ForgotPasswordError
}

class ForgotPasswordException(
    val error: ForgotPasswordError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause)
