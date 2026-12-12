package com.fridgewise.app.feature.inventory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExpiryRibbonTest {
    private val today = LocalDate.of(2026, 11, 28)

    @Test
    fun `null or more than seven days left shows no ribbon`() {
        assertNull(resolveExpiryRibbon(expiryDate = null, today = today))
        assertNull(resolveExpiryRibbon(expiryDate = today.plusDays(8), today = today))
        assertNull(resolveExpiryRibbon(expiryDate = today.plusDays(30), today = today))
    }

    @Test
    fun `four to seven days left returns yellow ribbon without shake`() {
        for (days in 4L..7L) {
            val spec = resolveExpiryRibbon(expiryDate = today.plusDays(days), today = today)
            assertNotNull(spec)
            assertEquals(ExpiryRibbonTier.YELLOW, spec!!.tier)
            assertEquals("Hết hạn trong $days ngày", spec.label)
            assertEquals(InventoryUiTokens.ExpiryRibbonYellow, spec.palette)
            assertFalse(spec.shouldShake)
        }
    }

    @Test
    fun `two to three days left returns orange ribbon without shake`() {
        for (days in 2L..3L) {
            val spec = resolveExpiryRibbon(expiryDate = today.plusDays(days), today = today)
            assertNotNull(spec)
            assertEquals(ExpiryRibbonTier.ORANGE, spec!!.tier)
            assertEquals("Hết hạn trong $days ngày", spec.label)
            assertEquals(InventoryUiTokens.ExpiryRibbonOrange, spec.palette)
            assertFalse(spec.shouldShake)
        }
    }

    @Test
    fun `one day left returns urgent red ribbon with shake`() {
        val spec = resolveExpiryRibbon(expiryDate = today.plusDays(1), today = today)
        assertNotNull(spec)
        assertEquals(ExpiryRibbonTier.RED_URGENT, spec!!.tier)
        assertEquals("Hết hạn trong 1 ngày", spec.label)
        assertEquals(InventoryUiTokens.ExpiryRibbonRedUrgent, spec.palette)
        assertTrue(spec.shouldShake)
    }

    @Test
    fun `zero days left returns today red ribbon with shake`() {
        val spec = resolveExpiryRibbon(expiryDate = today, today = today)
        assertNotNull(spec)
        assertEquals(ExpiryRibbonTier.RED_URGENT, spec!!.tier)
        assertEquals("Hết hạn hôm nay", spec.label)
        assertEquals(InventoryUiTokens.ExpiryRibbonRedUrgent, spec.palette)
        assertTrue(spec.shouldShake)
    }

    @Test
    fun `negative days left returns dark red expired ribbon without shake`() {
        for (days in listOf(-1L, -5L)) {
            val spec = resolveExpiryRibbon(expiryDate = today.plusDays(days), today = today)
            assertNotNull(spec)
            assertEquals(ExpiryRibbonTier.RED_EXPIRED, spec!!.tier)
            assertEquals("Đã quá hạn", spec.label)
            assertEquals(InventoryUiTokens.ExpiryRibbonRedExpired, spec.palette)
            assertFalse(spec.shouldShake)
        }
    }
}
