package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.data.model.RecipeAvailabilityDto
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeAvailabilityDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses the contract fixture with all four availability states`() {
        val dto = json.decodeFromString<RecipeAvailabilityDto>(RecipeAvailabilityFixtures.MATCHED_JSON)

        assertEquals("46208a76-3c4a-4ec3-b547-134815b53126", dto.recipeId)
        assertEquals("OK", dto.fridgeStatus)
        assertEquals("b1f7c0de-0000-4000-8000-000000000001", dto.fridgeId)
        assertEquals("2026-11-30", dto.evaluatedOn)
        assertEquals(2, dto.baseServings)
        assertEquals(4, dto.servings)
        assertTrue(dto.servingsScalable)
        assertEquals(4, dto.items.size)

        val available = dto.items[0]
        assertEquals("AVAILABLE", available.availability)
        assertEquals(400.0, available.requiredQtyBase)
        assertEquals(500.0, available.availableQtyBase)
        assertEquals(0.0, available.missingQtyBase)
        assertEquals("g", available.baseUnit)
        assertFalse(available.expiredInFridge)

        val possibly = dto.items[1]
        assertNull(possibly.requiredQtyBase)
        assertNull(possibly.availableQtyBase)
        assertNull(possibly.missingQtyBase)
        assertNull(possibly.baseUnit)

        val missing = dto.items[3]
        assertEquals("MISSING", missing.availability)
        assertEquals(2.0, missing.missingQtyBase)
        assertEquals("pcs", missing.baseUnit)
        assertTrue(missing.expiredInFridge)
    }

    @Test
    fun `toDomain maps OK payload to Matched with parsed enum values`() {
        val dto = json.decodeFromString<RecipeAvailabilityDto>(RecipeAvailabilityFixtures.MATCHED_JSON)

        val domain = dto.toDomain()

        val matched = domain as RecipeAvailability.Matched
        assertEquals("b1f7c0de-0000-4000-8000-000000000001", matched.fridgeId)
        assertEquals("2026-11-30", matched.evaluatedOn)
        assertEquals(4, matched.servings)
        assertEquals(
            listOf(
                IngredientAvailability.AVAILABLE,
                IngredientAvailability.POSSIBLY_AVAILABLE,
                IngredientAvailability.INSUFFICIENT,
                IngredientAvailability.MISSING,
            ),
            matched.items.map { it.availability },
        )
        assertTrue(matched.items[3].expiredInFridge)
        assertEquals(200.0, matched.items[2].missingQtyBase)
    }

    @Test
    fun `toDomain maps NO_ACTIVE_FRIDGE payload without items`() {
        val dto = json.decodeFromString<RecipeAvailabilityDto>(RecipeAvailabilityFixtures.NO_ACTIVE_FRIDGE_JSON)

        val domain = dto.toDomain()

        val noFridge = domain as RecipeAvailability.NoActiveFridge
        assertEquals(2, noFridge.baseServings)
        assertEquals(2, noFridge.servings)
        assertTrue(noFridge.servingsScalable)
    }

    @Test
    fun `unknown availability string degrades to POSSIBLY_AVAILABLE`() {
        val dto = json.decodeFromString<RecipeAvailabilityDto>(RecipeAvailabilityFixtures.UNKNOWN_AVAILABILITY_JSON)

        val domain = dto.toDomain() as RecipeAvailability.Matched

        assertEquals(IngredientAvailability.POSSIBLY_AVAILABLE, domain.items.single().availability)
        assertFalse(domain.servingsScalable)
        assertNull(domain.baseServings)
        assertNull(domain.servings)
    }
}
