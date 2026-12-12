package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.feature.auth.domain.model.ResetPasswordError

/**
 * Maps Supabase Auth `error_code` / HTTP status for password update requests
 * without exposing SDK types to domain/unit tests.
 */
internal object ResetPasswordErrorMapper {
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_TOO_MANY_REQUESTS = 429

    fun map(
        errorCode: String?,
        statusCode: Int?,
        weakPasswordReasons: List<String> = emptyList(),
    ): ResetPasswordError =
        when (errorCode) {
            "same_password" -> {
                ResetPasswordError.SamePassword
            }

            "weak_password" -> {
                ResetPasswordError.WeakPassword(weakPasswordReasons)
            }

            "session_not_found",
            "session_expired",
            "bad_jwt",
            "invalid_jwt",
            "no_authorization",
            "reauthentication_needed",
            -> {
                ResetPasswordError.SessionExpired
            }

            "over_request_rate_limit", "over_email_send_rate_limit" -> {
                ResetPasswordError.RateLimited
            }

            else -> {
                when (statusCode) {
                    HTTP_UNAUTHORIZED -> ResetPasswordError.SessionExpired
                    HTTP_TOO_MANY_REQUESTS -> ResetPasswordError.RateLimited
                    else -> ResetPasswordError.Unknown
                }
            }
        }
}
