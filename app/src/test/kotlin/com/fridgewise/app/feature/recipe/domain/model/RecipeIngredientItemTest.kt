package com.fridgewise.app.feature.recipe.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeIngredientItemTest {
    @Test
    fun `formattedQuantity combines quantity and unit when not estimate`() {
        val item =
            RecipeIngredientItem(
                id = "1",
                name = "Thịt gà",
                quantityText = "500",
                unitText = "g",
                isEstimate = false,
                sortOrder = 1,
            )

        assertEquals("500 g", item.formattedQuantity())
    }

    @Test
    fun `formattedQuantity trims whitespace and handles missing unit`() {
        val item =
            RecipeIngredientItem(
                id = "2",
                name = "Trứng gà",
                quantityText = " 2 ",
                unitText = "   ",
                isEstimate = false,
                sortOrder = 2,
            )

        assertEquals("2", item.formattedQuantity())
    }

    @Test
    fun `formattedQuantity returns null when estimate or missing quantity`() {
        val estimate =
            RecipeIngredientItem(
                id = "3",
                name = "Muối",
                quantityText = "1",
                unitText = "ít",
                isEstimate = true,
                sortOrder = 3,
            )
        val noQuantity =
            RecipeIngredientItem(
                id = "4",
                name = "Hành lá",
                quantityText = " ",
                unitText = "nhánh",
                isEstimate = false,
                sortOrder = 4,
            )

        assertNull(estimate.formattedQuantity())
        assertNull(noQuantity.formattedQuantity())
    }

    @Test
    fun `resolvedVideoUrl prefers explicit videoUrl and falls back to YouTube videoId`() {
        val withUrl = Recipe(id = "1", videoId = "yt1", videoUrl = "https://youtu.be/custom")
        val withIdOnly = Recipe(id = "2", videoId = "abc123", videoUrl = null)
        val withoutVideo = Recipe(id = "3", videoId = " ", videoUrl = null)

        assertEquals("https://youtu.be/custom", withUrl.resolvedVideoUrl())
        assertEquals("https://www.youtube.com/watch?v=abc123", withIdOnly.resolvedVideoUrl())
        assertNull(withoutVideo.resolvedVideoUrl())
    }
}
