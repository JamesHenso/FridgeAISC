package com.fridgewise.app.navigation

import com.fridgewise.app.ui.components.TopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FW-PL-04: bottom bar order and route mapping match docs/UI_REFERENCE.md §3.2. */
class TopLevelDestinationTest {
    @Test
    fun `tabs follow the reference order with Scan in the middle`() {
        assertEquals(
            listOf("RECIPES", "FAVORITES", "SCAN", "INVENTORY", "REPORT"),
            TopLevelDestination.entries.map { it.name },
        )
        assertTrue(TopLevelDestination.SCAN.isPrimaryAction)
        assertEquals(1, TopLevelDestination.entries.count { it.isPrimaryAction })
    }

    @Test
    fun `every tab maps to a distinct route and recipes is a nested graph`() {
        val routes = TopLevelDestination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
        assertEquals(RecipesGraph, TopLevelDestination.RECIPES.route)
    }
}
