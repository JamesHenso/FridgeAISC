package com.fridgewise.app.feature.profile.domain.usecase

import javax.inject.Inject

sealed interface ProfileNameValidation {
    data class Valid(
        val name: String,
    ) : ProfileNameValidation

    enum class Invalid : ProfileNameValidation {
        EMPTY,
        TOO_LONG,
    }
}

/**
 * Profile name rules from docs/contracts/F04_PROFILE_LOGOUT.md (D2):
 * trim + collapse internal whitespace runs, length 1..50. Pure Kotlin, no I/O.
 */
class ValidateProfileNameUseCase
    @Inject
    constructor() {
        operator fun invoke(rawName: String): ProfileNameValidation {
            val normalized = normalize(rawName)
            return when {
                normalized.isEmpty() -> ProfileNameValidation.Invalid.EMPTY
                normalized.length > NAME_MAX_LENGTH -> ProfileNameValidation.Invalid.TOO_LONG
                else -> ProfileNameValidation.Valid(normalized)
            }
        }

        companion object {
            const val NAME_MAX_LENGTH = 50

            fun normalize(rawName: String): String = rawName.trim().replace(WHITESPACE_RUNS, " ")

            private val WHITESPACE_RUNS = Regex("\\s+")
        }
    }
