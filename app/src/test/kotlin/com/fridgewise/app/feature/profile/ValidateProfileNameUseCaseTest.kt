package com.fridgewise.app.feature.profile

import com.fridgewise.app.feature.profile.domain.usecase.ProfileNameValidation
import com.fridgewise.app.feature.profile.domain.usecase.ValidateProfileNameUseCase
import org.junit.Assert.assertEquals
import org.junit.Test

/** T3: profile name rules (contract D2 / EC-1). */
class ValidateProfileNameUseCaseTest {
    private val validate = ValidateProfileNameUseCase()

    @Test
    fun `trims and collapses internal whitespace runs`() {
        assertEquals(
            ProfileNameValidation.Valid("Huy Đặng"),
            validate("  Huy   Đặng "),
        )
        assertEquals(
            ProfileNameValidation.Valid("Đặng Quang Huy"),
            validate("Đặng   Quang\t\tHuy"),
        )
    }

    @Test
    fun `blank and whitespace-only names are empty`() {
        assertEquals(ProfileNameValidation.Invalid.EMPTY, validate(""))
        assertEquals(ProfileNameValidation.Invalid.EMPTY, validate("   "))
        assertEquals(ProfileNameValidation.Invalid.EMPTY, validate(" \t \n "))
    }

    @Test
    fun `exactly 50 normalized chars is valid`() {
        val name = "a".repeat(ValidateProfileNameUseCase.NAME_MAX_LENGTH)
        assertEquals(ProfileNameValidation.Valid(name), validate(name))
    }

    @Test
    fun `51 chars is too long`() {
        val name = "a".repeat(ValidateProfileNameUseCase.NAME_MAX_LENGTH + 1)
        assertEquals(ProfileNameValidation.Invalid.TOO_LONG, validate(name))
    }

    @Test
    fun `vietnamese diacritics are preserved`() {
        assertEquals(
            ProfileNameValidation.Valid("Đặng Quang Huy"),
            validate("Đặng Quang Huy"),
        )
    }
}
