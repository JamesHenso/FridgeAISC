package com.fridgewise.app.feature.auth.domain.model

/** Normalized sign-up payload. See docs/contracts/F02_SIGN_UP.md §4. */
data class SignUpRequest(
    val name: String,
    val fridgeName: String,
    val email: String,
    val password: String,
)

/** Raw form input before normalization/validation. */
data class SignUpForm(
    val name: String = "",
    val fridgeName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String? = null,
    val acceptedTerms: Boolean = false,
)

enum class SignUpField { NAME, FRIDGE_NAME, EMAIL, PASSWORD, CONFIRM_PASSWORD, TERMS }

enum class SignUpFieldError {
    REQUIRED,
    TOO_LONG,
    INVALID_EMAIL,
    PASSWORD_TOO_SHORT,
    PASSWORD_TOO_LONG,
    PASSWORD_MISMATCH,
    TERMS_NOT_ACCEPTED,
}

sealed interface SignUpOutcome {
    /** Supabase returned a session: the user is signed in. */
    data object SignedIn : SignUpOutcome

    /** "Confirm email" is enabled: no session until the user clicks the email link. */
    data class ConfirmationRequired(
        val email: String,
    ) : SignUpOutcome
}

sealed interface SignUpError {
    data object EmailAlreadyRegistered : SignUpError

    data object InvalidEmail : SignUpError

    data class WeakPassword(
        val reasons: List<String>,
    ) : SignUpError

    data object RateLimited : SignUpError

    data object SignUpDisabled : SignUpError

    data object Network : SignUpError

    data object Unknown : SignUpError
}

class SignUpException(
    val error: SignUpError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause)
