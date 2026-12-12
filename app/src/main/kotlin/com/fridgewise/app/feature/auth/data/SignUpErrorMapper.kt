package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.feature.auth.domain.model.SignUpError

/**
 * Maps Supabase Auth `error_code` / HTTP status to app-level errors
 * (docs/contracts/F02_SIGN_UP.md §4.4). Kept free of SDK types so it is unit-testable.
 */
internal object SignUpErrorMapper {
    private const val HTTP_TOO_MANY_REQUESTS = 429

    fun map(
        errorCode: String?,
        statusCode: Int?,
        weakPasswordReasons: List<String> = emptyList(),
    ): SignUpError =
        when (errorCode) {
            "user_already_exists", "email_exists" -> SignUpError.EmailAlreadyRegistered
            "weak_password" -> SignUpError.WeakPassword(weakPasswordReasons)
            "email_address_invalid", "validation_failed" -> SignUpError.InvalidEmail
            "over_email_send_rate_limit", "over_request_rate_limit" -> SignUpError.RateLimited
            "signup_disabled", "email_provider_disabled" -> SignUpError.SignUpDisabled
            else -> if (statusCode == HTTP_TOO_MANY_REQUESTS) SignUpError.RateLimited else SignUpError.Unknown
        }
}
