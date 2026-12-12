package com.fridgewise.app.feature.recipe.data.model

import com.fridgewise.app.feature.ingredient.catalogImageUrl
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class RecipeSearchDto(
    val id: String,
    val name: String,
    val category: String = "",
    @SerialName("method") val cookingMethod: String = "",
    val description: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("video_id") val videoId: String? = null,
    @SerialName("recipe_details") val details: RecipeDetailsDto? = null,
    @SerialName("recipe_ingredients") val ingredientRows: List<RecipeIngredientDto> = emptyList(),
) {
    fun toDomain(): Recipe {
        val sortedIngredients = ingredientRows.sortedBy(RecipeIngredientDto::sortOrder)
        return Recipe(
            id = id,
            name = name,
            cookingMethod = cookingMethod,
            description = description.orEmpty(),
            ingredients = sortedIngredients.map(RecipeIngredientDto::name),
            instructions = details?.instructions?.toInstructionList().orEmpty(),
            imageUrl = catalogImageUrl(imageUrl),
            cookingTimeMinutes = details?.cookingTimeMinutes ?: 0,
            servings = details?.servings ?: 0,
            difficulty = details?.difficulty,
            category = category.trim(),
            videoId = videoId?.trim()?.takeIf { it.isNotEmpty() },
            videoUrl = details?.videoUrl?.trim()?.takeIf { it.isNotEmpty() },
            preparation = details?.preparation?.trim().orEmpty(),
            servingText = details?.servingText?.trim().orEmpty(),
            ingredientItems =
                sortedIngredients.mapIndexed { index, row ->
                    RecipeIngredientItem(
                        id = row.id.ifBlank { "ing_${index}_${row.sortOrder}" },
                        name = row.name.trim(),
                        ingredientId = row.ingredientId,
                        quantityText = row.quantityText,
                        quantityNum = row.quantityNum,
                        unitText = row.unitText,
                        isEstimate = row.isEstimate,
                        sortOrder = row.sortOrder,
                        imageUrl = catalogImageUrl(row.ingredient?.imageUrl),
                    )
                },
        )
    }
}

@Serializable
data class RecipeDetailsDto(
    val servings: Int? = null,
    @SerialName("time_minutes") val cookingTimeMinutes: Int? = null,
    val difficulty: String? = null,
    @SerialName("video_url") val videoUrl: String? = null,
    val preparation: String? = null,
    val instructions: JsonArray = JsonArray(emptyList()),
    @SerialName("serving_text") val servingText: String? = null,
)

@Serializable
data class RecipeIngredientDto(
    val name: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
    val id: String = "",
    @SerialName("ingredient_id") val ingredientId: String = "",
    @SerialName("quantity_text") val quantityText: String? = null,
    @SerialName("quantity_num") val quantityNum: Double? = null,
    @SerialName("unit_text") val unitText: String? = null,
    @SerialName("is_estimate") val isEstimate: Boolean = false,
    @SerialName("ingredients") val ingredient: IngredientRefDto? = null,
)

@Serializable
data class IngredientRefDto(
    @SerialName("image_url") val imageUrl: String? = null,
)

private fun JsonArray.toInstructionList(): List<String> =
    mapNotNull { step ->
        when (step) {
            is JsonPrimitive -> {
                step.contentOrNull
            }

            is JsonObject -> {
                sequenceOf("instruction", "text", "description", "step")
                    .mapNotNull { key ->
                        val primitive = step[key] as? JsonPrimitive ?: return@mapNotNull null
                        if (key == "step" && !primitive.isString) null else primitive.contentOrNull
                    }.firstOrNull()
            }

            else -> {
                null
            }
        }?.trim()?.takeIf(String::isNotEmpty)
    }
