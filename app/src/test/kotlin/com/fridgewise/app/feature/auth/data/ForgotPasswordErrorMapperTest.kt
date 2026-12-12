package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordError
import org.junit.Assert.assertEquals
import org.junit.Test

class ForgotPasswordErrorMapperTest {
    @Test
    fun `invalid email codes map to InvalidEmail`() {
        assertEquals(ForgotPasswordError.InvalidEmail, ForgotPasswordErrorMapper.map("email_address_invalid", 400))
        assertEquals(ForgotPasswordError.InvalidEmail, ForgotPasswordErrorMapper.map("validation_failed", 422))
    }

    @Test
    fun `rate limit codes and 429 map to RateLimited`() {
        assertEquals(
            ForgotPasswordError.RateLimited,
            ForgotPasswordErrorMapper.map("over_email_send_rate_limit", 429),
        )
        assertEquals(
            ForgotPasswordError.RateLimited,
            ForgotPasswordErrorMapper.map("over_request_rate_limit", 429),
        )
        assertEquals(ForgotPasswordError.RateLimited, ForgotPasswordErrorMapper.map(null, 429))
    }

    @Test
    fun `other errors map to Unknown`() {
        assertEquals(ForgotPasswordError.Unknown, ForgotPasswordErrorMapper.map("unexpected", 500))
        assertEquals(ForgotPasswordError.Unknown, ForgotPasswordErrorMapper.map(null, null))
    }

    @Test
    fun `unknown-account codes are accepted generically to prevent enumeration`() {
        assertEquals(true, ForgotPasswordErrorMapper.shouldReturnGenericSuccess("user_not_found"))
        assertEquals(true, ForgotPasswordErrorMapper.shouldReturnGenericSuccess("email_not_found"))
        assertEquals(false, ForgotPasswordErrorMapper.shouldReturnGenericSuccess("unexpected"))
    }
}
