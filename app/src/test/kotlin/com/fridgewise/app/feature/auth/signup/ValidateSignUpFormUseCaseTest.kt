package com.fridgewise.app.feature.auth.signup

import com.fridgewise.app.feature.auth.domain.model.SignUpField
import com.fridgewise.app.feature.auth.domain.model.SignUpFieldError
import com.fridgewise.app.feature.auth.domain.model.SignUpForm
import com.fridgewise.app.feature.auth.domain.usecase.SignUpValidationResult
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase
import com.fridgewise.app.feature.auth.signup.SignUpFixtures.VALID_FORM
import com.fridgewise.app.feature.auth.signup.SignUpFixtures.VALID_REQUEST
import org.junit.Assert.assertEquals
import org.junit.Test

/** Test cases V1–V9 in docs/contracts/F02_SIGN_UP.md §7.2 (aligned with Option 1 streamlined form). */
class ValidateSignUpFormUseCaseTest {
    private val validate = ValidateSignUpFormUseCase()

    private fun errorsOf(result: SignUpValidationResult) = (result as SignUpValidationResult.Invalid).errors

    @Test
    fun `V1 valid form produces normalized request`() {
        assertEquals(SignUpValidationResult.Valid(VALID_REQUEST), validate(VALID_FORM))
    }

    @Test
    fun `V2 blank name is required`() {
        val errors = errorsOf(validate(VALID_FORM.copy(name = "   ")))
        assertEquals(mapOf(SignUpField.NAME to SignUpFieldError.REQUIRED), errors)
    }

    @Test
    fun `blank fridge name auto-defaults from trimmed user name`() {
        val result = validate(VALID_FORM.copy(name = "  Nguyễn Hoàng Nam  ", fridgeName = "   "))
        assertEquals("Tủ lạnh của Nguyễn Hoàng Nam", (result as SignUpValidationResult.Valid).request.fridgeName)
    }

    @Test
    fun `V3 fridge name longer than 100 is rejected`() {
        val errors = errorsOf(validate(VALID_FORM.copy(fridgeName = "a".repeat(101))))
        assertEquals(mapOf(SignUpField.FRIDGE_NAME to SignUpFieldError.TOO_LONG), errors)
    }

    @Test
    fun `fridge name of exactly 100 characters is accepted`() {
        val result = validate(VALID_FORM.copy(fridgeName = "a".repeat(100)))
        assertEquals("a".repeat(100), (result as SignUpValidationResult.Valid).request.fridgeName)
    }

    @Test
    fun `V4 email is trimmed and lowercased`() {
        val result = validate(VALID_FORM.copy(email = "  Nam@Example.com "))
        assertEquals("nam@example.com", (result as SignUpValidationResult.Valid).request.email)
    }

    @Test
    fun `V5 malformed email is rejected`() {
        val errors = errorsOf(validate(VALID_FORM.copy(email = "nam@")))
        assertEquals(mapOf(SignUpField.EMAIL to SignUpFieldError.INVALID_EMAIL), errors)
    }

    @Test
    fun `V6 password shorter than 8 is rejected`() {
        val errors = errorsOf(validate(VALID_FORM.copy(password = "1234567", confirmPassword = "1234567")))
        assertEquals(mapOf(SignUpField.PASSWORD to SignUpFieldError.PASSWORD_TOO_SHORT), errors)
    }

    @Test
    fun `V6 password longer than 72 is rejected`() {
        val long = "x".repeat(73)
        val errors = errorsOf(validate(VALID_FORM.copy(password = long, confirmPassword = long)))
        assertEquals(mapOf(SignUpField.PASSWORD to SignUpFieldError.PASSWORD_TOO_LONG), errors)
    }

    @Test
    fun `null confirmPassword passes without mismatch error`() {
        val result = validate(VALID_FORM.copy(confirmPassword = null))
        assertEquals(SignUpValidationResult.Valid(VALID_REQUEST), result)
    }

    @Test
    fun `V7 non-null confirmation must match password`() {
        val errors = errorsOf(validate(VALID_FORM.copy(confirmPassword = "matkhau124")))
        assertEquals(mapOf(SignUpField.CONFIRM_PASSWORD to SignUpFieldError.PASSWORD_MISMATCH), errors)
    }

    @Test
    fun `V8 password keeps surrounding spaces`() {
        val spaced = " matkhau123 "
        val result = validate(VALID_FORM.copy(password = spaced, confirmPassword = spaced))
        assertEquals(spaced, (result as SignUpValidationResult.Valid).request.password)
    }

    @Test
    fun `V9 terms must be accepted when false`() {
        val errors = errorsOf(validate(VALID_FORM.copy(acceptedTerms = false)))
        assertEquals(mapOf(SignUpField.TERMS to SignUpFieldError.TERMS_NOT_ACCEPTED), errors)
    }

    @Test
    fun `empty streamlined form reports name, email, password, and terms errors`() {
        val errors = errorsOf(validate(SignUpForm()))
        assertEquals(
            setOf(SignUpField.NAME, SignUpField.EMAIL, SignUpField.PASSWORD, SignUpField.TERMS),
            errors.keys,
        )
    }
}
