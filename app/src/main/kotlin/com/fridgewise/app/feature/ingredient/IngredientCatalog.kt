package com.fridgewise.app.feature.ingredient

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.math.BigDecimal

@Serializable
data object IngredientCatalogDestination

@Serializable
data class IngredientDestination(
    val ingredientId: String,
    val action: IngredientAction = IngredientAction.DETAIL,
)

@Serializable
@Keep
enum class IngredientAction { DETAIL, ADD, RECIPES }

data class CatalogIngredient(
    val id: String,
    val name: String,
    val category: String,
    val imageUrl: String?,
    val baseUnit: String,
    val imageAsset: String? = null,
)

data class RelatedRecipe(
    val id: String,
    val name: String,
    val imageUrl: String?,
)

data class CatalogPage<T>(
    val items: List<T>,
    val hasMore: Boolean,
)

data class IngredientSelection(
    val ingredient: CatalogIngredient,
    val units: List<String>,
)

data class IngredientFoodDraft(
    val fridgeId: String,
    val ingredientId: String,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
)

interface IngredientRepository {
    suspend fun search(
        query: String,
        offset: Int,
    ): CatalogPage<CatalogIngredient>

    suspend fun getIngredient(id: String): IngredientSelection

    suspend fun relatedRecipes(
        id: String,
        offset: Int,
    ): CatalogPage<RelatedRecipe>

    suspend fun addFood(
        draft: IngredientFoodDraft,
        key: String,
    ): String
}
