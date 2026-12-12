package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.feature.auth.domain.model.ResetPasswordError
import org.junit.Assert.assertEquals
import org.junit.Test

class ResetPasswordErrorMapperTest {
    @Test
    fun `same_password maps to SamePassword`() {
        assertEquals(
            ResetPasswordError.SamePassword,
            ResetPasswordErrorMapper.map("same_password", 422),
        )
    }

    @Test
    fun `weak_password maps to WeakPassword with reasons`() {
        assertEquals(
            ResetPasswordError.WeakPassword(listOf("length")),
            ResetPasswordErrorMapper.map("weak_password", 422, listOf("length")),
        )
    }

    @Test
    fun `session errors and 401 map to SessionExpired`() {
        assertEquals(
            ResetPasswordError.SessionExpired,
            ResetPasswordErrorMapper.map("session_not_found", 403),
        )
        assertEquals(
            ResetPasswordError.SessionExpired,
            ResetPasswordErrorMapper.map("session_expired", 401),
        )
        assertEquals(
            ResetPasswordError.SessionExpired,
            ResetPasswordErrorMapper.map("bad_jwt", 401),
        )
        assertEquals(
            ResetPasswordError.SessionExpired,
            ResetPasswordErrorMapper.map("reauthentication_needed", 401),
        )
        assertEquals(
            ResetPasswordError.SessionExpired,
            ResetPasswordErrorMapper.map(null, 401),
        )
    }

    @Test
    fun `rate limit codes and 429 map to RateLimited`() {
        assertEquals(
            ResetPasswordError.RateLimited,
            ResetPasswordErrorMapper.map("over_request_rate_limit", 429),
        )
        assertEquals(
            ResetPasswordError.RateLimited,
            ResetPasswordErrorMapper.map(null, 429),
        )
    }

    @Test
    fun `other errors map to Unknown`() {
        assertEquals(ResetPasswordError.Unknown, ResetPasswordErrorMapper.map("unexpected", 500))
        assertEquals(ResetPasswordError.Unknown, ResetPasswordErrorMapper.map(null, null))
    }
}
