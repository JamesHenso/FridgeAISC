package com.fridgewise.app.feature.auth.domain.model

sealed interface ResetPasswordError {
    data object ConfigurationError : ResetPasswordError

    data object SessionExpired : ResetPasswordError

    data object SamePassword : ResetPasswordError

    data class WeakPassword(
        val reasons: List<String> = emptyList(),
    ) : ResetPasswordError

    data object RateLimited : ResetPasswordError

    data object Network : ResetPasswordError

    data object Unknown : ResetPasswordError
}

class ResetPasswordException(
    val error: ResetPasswordError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause)
