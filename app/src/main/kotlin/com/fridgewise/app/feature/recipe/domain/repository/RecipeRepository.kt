package com.fridgewise.app.feature.recipe.domain.repository

import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor
import com.fridgewise.app.feature.recipe.domain.model.FavoritePage
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability

data class RecipePage(
    val data: List<Recipe>,
    val page: Int,
    val limit: Int,
    val total: Int,
    val totalPages: Int,
)

interface RecipeRepository {
    suspend fun search(
        query: String,
        cookingMethod: String?,
        page: Int,
        limit: Int,
    ): RecipePage

    suspend fun search(
        query: String,
        cookingMethod: String?,
        category: String?,
        page: Int,
        limit: Int,
    ): RecipePage = search(query, cookingMethod, page, limit)

    suspend fun getRecipeDetail(recipeId: String): Recipe =
        throw UnsupportedOperationException("getRecipeDetail is not implemented")

    suspend fun isFavorite(recipeId: String): Boolean =
        throw UnsupportedOperationException("isFavorite is not implemented")

    suspend fun getFavoriteIds(): Set<String> = throw UnsupportedOperationException("getFavoriteIds is not implemented")

    suspend fun getFavorites(
        cursor: FavoriteCursor? = null,
        limit: Int = 20,
    ): FavoritePage = throw UnsupportedOperationException("getFavorites is not implemented")

    suspend fun getRecipeAvailability(
        recipeId: String,
        servings: Int?,
    ): RecipeAvailability = throw UnsupportedOperationException("getRecipeAvailability is not implemented")

    suspend fun setFavorite(
        recipeId: String,
        favorite: Boolean,
    ): Unit = throw UnsupportedOperationException("setFavorite is not implemented")
}
