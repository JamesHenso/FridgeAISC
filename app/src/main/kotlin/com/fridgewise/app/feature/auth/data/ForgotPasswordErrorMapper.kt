package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordError

/**
 * Maps Supabase Auth `error_code` / HTTP status for password reset requests
 * without exposing SDK types to domain/unit tests.
 */
internal object ForgotPasswordErrorMapper {
    private const val HTTP_TOO_MANY_REQUESTS = 429

    /** Supabase may surface these codes depending on project anti-enumeration settings. */
    fun shouldReturnGenericSuccess(errorCode: String?): Boolean =
        errorCode == "user_not_found" || errorCode == "email_not_found"

    fun map(
        errorCode: String?,
        statusCode: Int?,
    ): ForgotPasswordError =
        when (errorCode) {
            "email_address_invalid", "validation_failed" -> {
                ForgotPasswordError.InvalidEmail
            }

            "over_email_send_rate_limit", "over_request_rate_limit" -> {
                ForgotPasswordError.RateLimited
            }

            else -> {
                if (statusCode ==
                    HTTP_TOO_MANY_REQUESTS
                ) {
                    ForgotPasswordError.RateLimited
                } else {
                    ForgotPasswordError.Unknown
                }
            }
        }
}
