package com.fridgewise.app.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SupabaseClientProviderTest {
    @Test
    fun `missing configuration is reported without creating client`() {
        val provider = SupabaseClientProvider("", "")

        assertNotNull(provider.configurationError)
        assertNull(provider.getOrNull())
    }

    @Test
    fun `complete configuration passes validation`() {
        val configuration = SupabaseConfiguration("https://project.supabase.co", "publishable-key")

        assertNull(configuration.validationError)
        assertEquals("https://project.supabase.co", configuration.normalizedUrl)
    }

    @Test
    fun `strips trailing rest v1 suffix from supabase url`() {
        val configuration = SupabaseConfiguration("https://project.supabase.co/rest/v1/", "publishable-key")

        assertNull(configuration.validationError)
        assertEquals("https://project.supabase.co", configuration.normalizedUrl)
    }

    @Test
    fun `password reset redirect matches the Android recovery intent filter`() {
        assertEquals("fridgewise://reset-password", SupabaseClientProvider.PASSWORD_RESET_REDIRECT_URL)
    }
}
