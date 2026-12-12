package com.fridgewise.app.feature.recipe.data.remote

import com.fridgewise.app.feature.recipe.data.model.FavoriteEntryDto
import com.fridgewise.app.feature.recipe.data.model.RecipeAvailabilityDto
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor

data class RecipeRemotePage(
    val recipes: List<RecipeSearchDto>,
    val total: Int,
)

interface RecipeRemoteDataSource {
    suspend fun search(
        normalizedQuery: String,
        cookingMethod: String?,
        offset: Long,
        limit: Int,
    ): RecipeRemotePage

    suspend fun search(
        normalizedQuery: String,
        cookingMethod: String?,
        category: String?,
        offset: Long,
        limit: Int,
    ): RecipeRemotePage = search(normalizedQuery, cookingMethod, offset, limit)

    suspend fun getRecipeDetail(recipeId: String): RecipeSearchDto? = null

    suspend fun getFavorites(
        userId: String,
        cursor: FavoriteCursor?,
        limit: Int,
    ): List<FavoriteEntryDto> = throw UnsupportedOperationException("getFavorites is not implemented")

    suspend fun getFavoriteIds(
        userId: String,
        after: String?,
        limit: Int,
    ): List<String> = throw UnsupportedOperationException("getFavoriteIds is not implemented")

    suspend fun getRecipeAvailability(
        recipeId: String,
        servings: Int?,
    ): RecipeAvailabilityDto = throw UnsupportedOperationException("getRecipeAvailability is not implemented")

    suspend fun isFavorite(
        userId: String,
        recipeId: String,
    ): Boolean = throw UnsupportedOperationException("isFavorite is not implemented")

    suspend fun addFavorite(
        userId: String,
        recipeId: String,
    ): Unit = throw UnsupportedOperationException("addFavorite is not implemented")

    suspend fun removeFavorite(
        userId: String,
        recipeId: String,
    ): Unit = throw UnsupportedOperationException("removeFavorite is not implemented")
}
