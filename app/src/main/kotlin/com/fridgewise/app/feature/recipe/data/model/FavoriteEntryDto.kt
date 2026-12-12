package com.fridgewise.app.feature.recipe.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FavoriteEntryDto(
    @SerialName("recipe_id") val recipeId: String,
    @SerialName("created_at") val createdAt: String,
    val recipes: RecipeSearchDto,
)
