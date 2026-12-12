package com.fridgewise.app.feature.recipe.domain

import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Formats recipe ingredient quantities for display. When a servings factor is given,
 * `quantity_num` is scaled and rendered Vietnamese style (max 2 decimals, trailing zeros
 * stripped, comma decimal separator); free-text `quantity_text` is never scaled
 * (F16_RECIPE_DETAIL.md D6, §9.2).
 */
object IngredientQuantityFormatter {
    /**
     * Returns the display quantity for [item] scaled by [factor], or `null` when the row
     * is an estimate so the UI can render "Vừa đủ".
     */
    fun format(
        item: RecipeIngredientItem,
        factor: Double,
    ): String? {
        if (item.isEstimate) return null
        val quantityNum = item.quantityNum
        if (quantityNum != null) {
            val unit = item.unitText?.trim()?.takeIf { it.isNotEmpty() }
            val scaled = formatNumber(quantityNum * factor)
            return if (unit != null) "$scaled $unit" else scaled
        }
        return item.formattedQuantity()
    }

    /** Formats a base quantity with its unit, e.g. `formatBase(100, "g")` -> "100 g". */
    fun formatBase(
        qty: Double,
        unit: String,
    ): String {
        val trimmedUnit = unit.trim()
        val number = formatNumber(qty)
        return if (trimmedUnit.isEmpty()) number else "$number $trimmedUnit"
    }

    private fun formatNumber(value: Double): String {
        val rounded =
            BigDecimal
                .valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros()
        return rounded.toPlainString().replace('.', ',')
    }
}
