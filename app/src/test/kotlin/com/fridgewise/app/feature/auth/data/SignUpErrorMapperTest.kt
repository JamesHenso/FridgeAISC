package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.feature.auth.domain.model.SignUpError
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mapping table in docs/contracts/F02_SIGN_UP.md §4.4. */
class SignUpErrorMapperTest {
    @Test
    fun `existing user codes map to EmailAlreadyRegistered`() {
        assertEquals(SignUpError.EmailAlreadyRegistered, SignUpErrorMapper.map("user_already_exists", 422))
        assertEquals(SignUpError.EmailAlreadyRegistered, SignUpErrorMapper.map("email_exists", 422))
    }

    @Test
    fun `weak password keeps reasons`() {
        assertEquals(
            SignUpError.WeakPassword(listOf("length")),
            SignUpErrorMapper.map("weak_password", 422, listOf("length")),
        )
    }

    @Test
    fun `invalid email codes map to InvalidEmail`() {
        assertEquals(SignUpError.InvalidEmail, SignUpErrorMapper.map("email_address_invalid", 400))
        assertEquals(SignUpError.InvalidEmail, SignUpErrorMapper.map("validation_failed", 422))
    }

    @Test
    fun `rate limit codes and plain 429 map to RateLimited`() {
        assertEquals(SignUpError.RateLimited, SignUpErrorMapper.map("over_email_send_rate_limit", 429))
        assertEquals(SignUpError.RateLimited, SignUpErrorMapper.map("over_request_rate_limit", 429))
        assertEquals(SignUpError.RateLimited, SignUpErrorMapper.map(null, 429))
    }

    @Test
    fun `disabled signup maps to SignUpDisabled`() {
        assertEquals(SignUpError.SignUpDisabled, SignUpErrorMapper.map("signup_disabled", 422))
        assertEquals(SignUpError.SignUpDisabled, SignUpErrorMapper.map("email_provider_disabled", 422))
    }

    @Test
    fun `anything else maps to Unknown`() {
        assertEquals(SignUpError.Unknown, SignUpErrorMapper.map("unexpected_failure", 500))
        assertEquals(SignUpError.Unknown, SignUpErrorMapper.map(null, null))
    }
}
