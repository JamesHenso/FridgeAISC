package com.fridgewise.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupabaseAuthSessionProviderTest {
    @Test
    fun `reads live trimmed token from supplier`() {
        var current: String? = "  jwt-token-1  "
        val provider = SupabaseAuthSessionProvider(tokenSupplier = { current })

        assertEquals("jwt-token-1", provider.currentAccessToken())

        current = "jwt-token-2"
        assertEquals("jwt-token-2", provider.currentAccessToken())
    }

    @Test
    fun `returns null when supplier has no token or blank token`() {
        var current: String? = null
        val provider = SupabaseAuthSessionProvider(tokenSupplier = { current })

        assertNull(provider.currentAccessToken())

        current = "   "
        assertNull(provider.currentAccessToken())
    }

    @Test
    fun `reads trimmed currentUserId and returns null when blank`() {
        var userId: String? = "  user-uuid-1  "
        val provider =
            SupabaseAuthSessionProvider(
                tokenSupplier = { "token" },
                userIdSupplier = { userId },
            )

        assertEquals("user-uuid-1", provider.currentUserId())

        userId = "   "
        assertNull(provider.currentUserId())

        userId = null
        assertNull(provider.currentUserId())
    }
}
