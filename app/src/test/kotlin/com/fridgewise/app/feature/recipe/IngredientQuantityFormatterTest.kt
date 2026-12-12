package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.domain.IngredientQuantityFormatter
import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IngredientQuantityFormatterTest {
    @Test
    fun `scales quantity_num and strips trailing zeros`() {
        val item =
            RecipeIngredientItem(
                name = "Thịt gà",
                quantityNum = 1.5,
                unitText = "kg",
            )

        assertEquals("3 kg", IngredientQuantityFormatter.format(item, factor = 2.0))
    }

    @Test
    fun `scales quantity_num with comma decimal separator`() {
        val item =
            RecipeIngredientItem(
                name = "Đường",
                quantityNum = 0.5,
                unitText = "muỗng",
            )

        assertEquals("1,5 muỗng", IngredientQuantityFormatter.format(item, factor = 3.0))
    }

    @Test
    fun `keeps quantity_text verbatim when quantity_num is missing`() {
        val item =
            RecipeIngredientItem(
                name = "Hành lá",
                quantityText = "1/2 bó",
            )

        assertEquals("1/2 bó", IngredientQuantityFormatter.format(item, factor = 4.0))
    }

    @Test
    fun `is_estimate returns null so UI renders Vừa đủ`() {
        val item =
            RecipeIngredientItem(
                name = "Muối",
                quantityText = "vừa đủ",
                isEstimate = true,
            )

        assertNull(IngredientQuantityFormatter.format(item, factor = 2.0))
    }

    @Test
    fun `factor of one still formats quantity_num`() {
        val item =
            RecipeIngredientItem(
                name = "Cà chua",
                quantityNum = 2.0,
                unitText = "quả",
            )

        assertEquals("2 quả", IngredientQuantityFormatter.format(item, factor = 1.0))
    }

    @Test
    fun `scaled quantity without unit renders the number only`() {
        val item =
            RecipeIngredientItem(
                name = "Trứng",
                quantityNum = 1.25,
            )

        assertEquals("2,5", IngredientQuantityFormatter.format(item, factor = 2.0))
    }

    @Test
    fun `formatBase renders quantity with its base unit`() {
        assertEquals("100 g", IngredientQuantityFormatter.formatBase(100.0, "g"))
        assertEquals("2 pcs", IngredientQuantityFormatter.formatBase(2.0, "pcs"))
        assertEquals("1,5 ml", IngredientQuantityFormatter.formatBase(1.5, "ml"))
    }
}
