package com.fridgewise.app.feature.recipe.data.model

import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailabilityItem
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** DTO of `public.get_recipe_availability` (docs/contracts/F16_RECIPE_DETAIL.md §5.1, §6). */
@Serializable
data class RecipeAvailabilityDto(
    @SerialName("recipe_id") val recipeId: String,
    @SerialName("fridge_status") val fridgeStatus: String,
    @SerialName("fridge_id") val fridgeId: String? = null,
    @SerialName("evaluated_on") val evaluatedOn: String = "",
    @SerialName("base_servings") val baseServings: Int? = null,
    val servings: Int? = null,
    @SerialName("servings_scalable") val servingsScalable: Boolean = false,
    val items: List<RecipeIngredientAvailabilityDto> = emptyList(),
) {
    fun toDomain(): RecipeAvailability =
        if (fridgeStatus == FRIDGE_STATUS_NO_ACTIVE) {
            RecipeAvailability.NoActiveFridge(
                baseServings = baseServings,
                servings = servings,
                servingsScalable = servingsScalable,
            )
        } else {
            RecipeAvailability.Matched(
                fridgeId = fridgeId,
                evaluatedOn = evaluatedOn,
                baseServings = baseServings,
                servings = servings,
                servingsScalable = servingsScalable,
                items = items.map(RecipeIngredientAvailabilityDto::toDomain),
            )
        }

    companion object {
        const val FRIDGE_STATUS_NO_ACTIVE = "NO_ACTIVE_FRIDGE"
    }
}

@Serializable
data class RecipeIngredientAvailabilityDto(
    @SerialName("recipe_ingredient_id") val recipeIngredientId: String,
    @SerialName("ingredient_id") val ingredientId: String,
    val availability: String,
    @SerialName("required_qty_base") val requiredQtyBase: Double? = null,
    @SerialName("available_qty_base") val availableQtyBase: Double? = null,
    @SerialName("missing_qty_base") val missingQtyBase: Double? = null,
    @SerialName("base_unit") val baseUnit: String? = null,
    @SerialName("expired_in_fridge") val expiredInFridge: Boolean = false,
) {
    fun toDomain(): IngredientAvailabilityItem =
        IngredientAvailabilityItem(
            recipeIngredientId = recipeIngredientId,
            ingredientId = ingredientId,
            availability = IngredientAvailability.fromString(availability),
            requiredQtyBase = requiredQtyBase,
            availableQtyBase = availableQtyBase,
            missingQtyBase = missingQtyBase,
            baseUnit = baseUnit,
            expiredInFridge = expiredInFridge,
        )
}
