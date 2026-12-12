package com.fridgewise.app.feature.profile.data

import com.fridgewise.app.feature.profile.domain.model.ProfileError

/**
 * Maps Supabase Auth `error_code` / HTTP status to app-level errors
 * (docs/contracts/F04_PROFILE_LOGOUT.md §3.6). Kept free of SDK types so it is unit-testable.
 */
internal object ProfileErrorMapper {
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_TOO_MANY_REQUESTS = 429

    fun map(
        errorCode: String?,
        statusCode: Int?,
    ): ProfileError =
        when (errorCode) {
            "invalid_credentials" -> {
                ProfileError.WrongCurrentPassword("Mật khẩu hiện tại không đúng.")
            }

            "weak_password" -> {
                ProfileError.WeakPassword("Mật khẩu mới quá yếu.")
            }

            "same_password" -> {
                ProfileError.SamePassword("Mật khẩu mới phải khác mật khẩu hiện tại.")
            }

            "session_not_found",
            "session_expired",
            "bad_jwt",
            "invalid_jwt",
            "no_authorization",
            "reauthentication_needed",
            -> {
                ProfileError.Unauthorized("Phiên đăng nhập đã hết hạn.")
            }

            "over_request_rate_limit", "over_email_send_rate_limit" -> {
                ProfileError.RateLimited("Thử lại sau ít phút.")
            }

            else -> {
                when (statusCode) {
                    HTTP_UNAUTHORIZED -> ProfileError.Unauthorized("Phiên đăng nhập đã hết hạn.")
                    HTTP_TOO_MANY_REQUESTS -> ProfileError.RateLimited("Thử lại sau ít phút.")
                    else -> ProfileError.Unknown("Đã có lỗi xảy ra.")
                }
            }
        }
}
