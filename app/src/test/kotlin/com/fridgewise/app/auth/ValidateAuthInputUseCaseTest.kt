package com.fridgewise.app.auth

import com.fridgewise.app.domain.usecase.AuthValidationError
import com.fridgewise.app.domain.usecase.ValidateAuthInputUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateAuthInputUseCaseTest {
    private val validator = ValidateAuthInputUseCase()

    @Test
    fun `sign in rejects malformed email`() {
        val result = validator.validateSignIn(email = "invalid-email@", password = "secret123")

        assertFalse(result.isValid)
        assertEquals(AuthValidationError.INVALID_EMAIL_FORMAT, result.emailError)
        assertNull(result.passwordError)
    }

    @Test
    fun `sign in rejects blank password`() {
        val result = validator.validateSignIn(email = "user@example.com", password = "   ")

        assertFalse(result.isValid)
        assertEquals(AuthValidationError.EMPTY_FIELD, result.passwordError)
    }

    @Test
    fun `sign in accepts valid email and nonblank password`() {
        val result = validator.validateSignIn(email = "user@example.com", password = "password")

        assertTrue(result.isValid)
    }
}
