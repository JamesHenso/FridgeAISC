package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeCookingMethodsTest {
    @Test
    fun `all eleven filters map to exact database values`() {
        val expected =
            listOf(
                "Canh/Súp",
                "Chiên",
                "Gỏi/Trộn",
                "Hấp/Tiềm",
                "Hầm",
                "Kho",
                "Lẩu",
                "Món xào",
                "Nướng",
                "Om/Rim",
                "Quay/Rôti",
            )

        assertEquals(expected, RecipeCookingMethods.filters.drop(1).map { it.databaseValue })
        expected.forEach { assertEquals(it, RecipeCookingMethods.databaseValueFor(it)) }
    }

    @Test
    fun `all and unknown filters never reach database`() {
        assertNull(RecipeCookingMethods.databaseValueFor(RecipeCookingMethods.ALL))
        assertNull(RecipeCookingMethods.databaseValueFor("Luộc"))
    }
}
