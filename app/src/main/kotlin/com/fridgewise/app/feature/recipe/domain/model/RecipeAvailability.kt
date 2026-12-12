package com.fridgewise.app.feature.recipe.domain.model

/** Pantry availability states of one recipe ingredient (F16_RECIPE_DETAIL.md §4). */
enum class IngredientAvailability {
    AVAILABLE,
    POSSIBLY_AVAILABLE,
    INSUFFICIENT,
    MISSING,
    ;

    companion object {
        /** Unknown enum strings degrade to [POSSIBLY_AVAILABLE] instead of crashing. */
        fun fromString(value: String?): IngredientAvailability =
            entries.firstOrNull { it.name == value } ?: POSSIBLY_AVAILABLE
    }
}

data class IngredientAvailabilityItem(
    val recipeIngredientId: String,
    val ingredientId: String,
    val availability: IngredientAvailability,
    val requiredQtyBase: Double? = null,
    val availableQtyBase: Double? = null,
    val missingQtyBase: Double? = null,
    val baseUnit: String? = null,
    val expiredInFridge: Boolean = false,
)

sealed interface RecipeAvailability {
    val baseServings: Int?
    val servings: Int?
    val servingsScalable: Boolean

    data class Matched(
        val fridgeId: String?,
        val evaluatedOn: String,
        override val baseServings: Int?,
        override val servings: Int?,
        override val servingsScalable: Boolean,
        val items: List<IngredientAvailabilityItem>,
    ) : RecipeAvailability

    data class NoActiveFridge(
        override val baseServings: Int?,
        override val servings: Int?,
        override val servingsScalable: Boolean,
    ) : RecipeAvailability
}
