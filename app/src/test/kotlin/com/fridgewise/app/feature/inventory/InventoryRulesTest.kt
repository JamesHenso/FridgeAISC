package com.fridgewise.app.feature.inventory

import com.fridgewise.app.feature.inventory.domain.INVENTORY_EXPIRY_THRESHOLD_DAYS
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.matches
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InventoryRulesTest {
    private val today = LocalDate.parse("2026-11-28")

    @Test
    fun `expiry groups use exclusive boundaries and dashboard threshold`() {
        val due = food("2026-11-28")
        val tomorrow = food("2026-11-29")
        val boundary = food("2026-12-01")
        val after = food("2026-12-02")
        val expired = food("2026-11-27")
        val noExpiry = food(null)

        assertTrue(due.matches(InventoryFilter.USE_TODAY, today, 3))
        assertTrue(tomorrow.matches(InventoryFilter.EXPIRING_SOON, today, 3))
        assertTrue(boundary.matches(InventoryFilter.EXPIRING_SOON, today, 3))
        assertTrue(after.matches(InventoryFilter.STOCK_OK, today, 3))
        assertTrue(expired.matches(InventoryFilter.EXPIRED, today, 3))
        assertTrue(noExpiry.matches(InventoryFilter.STOCK_OK, today, 3))
        assertFalse(due.matches(InventoryFilter.EXPIRING_SOON, today, 3))
    }

    @Test
    fun `dashboard uses fixed three day expiry threshold`() {
        assertFalse(
            food("2026-12-02").matches(
                InventoryFilter.EXPIRING_SOON,
                today,
                INVENTORY_EXPIRY_THRESHOLD_DAYS,
            ),
        )
        assertTrue(
            food("2026-12-02").matches(
                InventoryFilter.STOCK_OK,
                today,
                INVENTORY_EXPIRY_THRESHOLD_DAYS,
            ),
        )
        assertTrue(
            food("2026-12-01").matches(
                InventoryFilter.EXPIRING_SOON,
                today,
                INVENTORY_EXPIRY_THRESHOLD_DAYS,
            ),
        )
    }

    private fun food(expiry: String?) =
        InventoryFood(
            id = expiry ?: "no-expiry",
            fridgeId = "fridge",
            name = "Food",
            rawName = null,
            quantity = 1.0,
            unit = "cái",
            expiryDate = expiry?.let(LocalDate::parse),
        )
}
