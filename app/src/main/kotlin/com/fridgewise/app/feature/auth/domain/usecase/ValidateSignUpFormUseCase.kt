package com.fridgewise.app.feature.auth.domain.usecase

import com.fridgewise.app.feature.auth.domain.model.SignUpField
import com.fridgewise.app.feature.auth.domain.model.SignUpFieldError
import com.fridgewise.app.feature.auth.domain.model.SignUpForm
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import javax.inject.Inject

sealed interface SignUpValidationResult {
    data class Valid(
        val request: SignUpRequest,
    ) : SignUpValidationResult

    data class Invalid(
        val errors: Map<SignUpField, SignUpFieldError>,
    ) : SignUpValidationResult
}

/** Client-side rules from docs/contracts/F02_SIGN_UP.md §4.2 (Option 1 streamlined flow). Pure Kotlin, no I/O. */
class ValidateSignUpFormUseCase
    @Inject
    constructor() {
        operator fun invoke(form: SignUpForm): SignUpValidationResult {
            val name = form.name.trim()
            val rawFridgeName = form.fridgeName.trim()
            val resolvedFridgeName =
                if (rawFridgeName.isEmpty()) {
                    defaultFridgeNameFor(name)
                } else {
                    rawFridgeName
                }
            val email = form.email.trim().lowercase()
            val errors = linkedMapOf<SignUpField, SignUpFieldError>()

            textError(name)?.let { errors[SignUpField.NAME] = it }
            if (rawFridgeName.length > MAX_TEXT_LENGTH) {
                errors[SignUpField.FRIDGE_NAME] = SignUpFieldError.TOO_LONG
            }
            if (email.length > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.matches(email)) {
                errors[SignUpField.EMAIL] = SignUpFieldError.INVALID_EMAIL
            }
            when {
                form.password.length < MIN_PASSWORD_LENGTH -> {
                    errors[SignUpField.PASSWORD] = SignUpFieldError.PASSWORD_TOO_SHORT
                }

                form.password.length > MAX_PASSWORD_LENGTH -> {
                    errors[SignUpField.PASSWORD] = SignUpFieldError.PASSWORD_TOO_LONG
                }
            }
            if (form.confirmPassword != null && form.confirmPassword != form.password) {
                errors[SignUpField.CONFIRM_PASSWORD] = SignUpFieldError.PASSWORD_MISMATCH
            }
            if (!form.acceptedTerms) {
                errors[SignUpField.TERMS] = SignUpFieldError.TERMS_NOT_ACCEPTED
            }

            return if (errors.isEmpty()) {
                SignUpValidationResult.Valid(
                    SignUpRequest(
                        name = name,
                        fridgeName = resolvedFridgeName,
                        email = email,
                        password = form.password,
                    ),
                )
            } else {
                SignUpValidationResult.Invalid(errors)
            }
        }

        private fun textError(value: String): SignUpFieldError? =
            when {
                value.isEmpty() -> SignUpFieldError.REQUIRED
                value.length > MAX_TEXT_LENGTH -> SignUpFieldError.TOO_LONG
                else -> null
            }

        private fun defaultFridgeNameFor(trimmedName: String): String =
            if (trimmedName.isEmpty()) {
                DEFAULT_FRIDGE_FALLBACK
            } else {
                "$DEFAULT_FRIDGE_PREFIX$trimmedName".take(MAX_TEXT_LENGTH)
            }

        companion object {
            const val MAX_TEXT_LENGTH = 100
            const val MAX_EMAIL_LENGTH = 254
            const val MIN_PASSWORD_LENGTH = 8
            const val MAX_PASSWORD_LENGTH = 72
            const val DEFAULT_FRIDGE_PREFIX = "Tủ lạnh của "
            const val DEFAULT_FRIDGE_FALLBACK = "Tủ lạnh của tôi"
            private val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        }
    }
