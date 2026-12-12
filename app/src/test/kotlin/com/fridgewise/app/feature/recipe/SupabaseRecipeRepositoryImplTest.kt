package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.data.RecipeSearchNormalizer
import com.fridgewise.app.feature.recipe.data.SupabaseRecipeRepositoryImpl
import org.junit.Assert.assertEquals
import org.junit.Test

class SupabaseRecipeRepositoryImplTest {
    @Test
    fun `normalizes Vietnamese search text like database trigger`() {
        val cases =
            mapOf(
                "Đậu" to "dau",
                "đậu" to "dau",
                "ĐỎ" to "do",
                "Cá kho" to "ca kho",
                "  cá   kho  " to "ca kho",
                "" to "",
                "%_" to "%_",
            )

        cases.forEach { (input, expected) ->
            assertEquals(expected, RecipeSearchNormalizer.normalize(input))
        }
    }

    @Test
    fun `total page calculation does not overflow`() {
        assertEquals(Int.MAX_VALUE, SupabaseRecipeRepositoryImpl.calculateTotalPages(Int.MAX_VALUE, 1))
        assertEquals(1, SupabaseRecipeRepositoryImpl.calculateTotalPages(0, 10))
        assertEquals(3, SupabaseRecipeRepositoryImpl.calculateTotalPages(21, 10))
    }
}
