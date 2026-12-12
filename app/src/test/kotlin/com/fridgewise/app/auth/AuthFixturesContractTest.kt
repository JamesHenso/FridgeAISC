package com.fridgewise.app.auth

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthFixturesContractTest {
    @Test
    fun `session_success fixture exists and includes required contract fields`() {
        val content = readFixture("fixtures/auth/session_success.json")

        assertTrue(content.contains("\"access_token\""))
        assertTrue(content.contains("\"refresh_token\""))
        assertTrue(content.contains("\"expires_at\""))
        assertTrue(content.contains("\"id\""))
        assertTrue(content.contains("\"email\""))
    }

    @Test
    fun `error fixtures exist and match Supabase error_code values`() {
        val invalidCreds = readFixture("fixtures/auth/error_invalid_credentials.json")
        val notConfirmed = readFixture("fixtures/auth/error_email_not_confirmed.json")

        assertTrue(invalidCreds.contains("\"invalid_credentials\""))
        assertTrue(notConfirmed.contains("\"email_not_confirmed\""))
    }

    private fun readFixture(path: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream(path)
        assertNotNull("Missing fixture resource: $path", stream)
        return stream!!.bufferedReader().use { it.readText() }
    }
}
