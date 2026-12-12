package com.fridgewise.app.feature.recipe.domain.model

import java.time.OffsetDateTime

data class FavoriteCursor(
    val createdAt: OffsetDateTime,
    val recipeId: String,
)

data class FavoritePage(
    val recipes: List<Recipe>,
    val nextCursor: FavoriteCursor?,
)

enum class FavoriteError {
    Validation,
    Unauthenticated,
    Forbidden,
    RecipeNotFound,
    Network,
    Data,
    Service,
}

class FavoriteException(
    val error: FavoriteError,
    cause: Throwable? = null,
) : Exception(null, cause)
