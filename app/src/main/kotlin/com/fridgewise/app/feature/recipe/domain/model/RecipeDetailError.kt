package com.fridgewise.app.feature.recipe.domain.model

sealed interface RecipeDetailError {
    data object Network : RecipeDetailError

    data object Unauthorized : RecipeDetailError

    data object NotFound : RecipeDetailError

    data object InvalidServings : RecipeDetailError

    data object Unknown : RecipeDetailError
}

class RecipeDetailException(
    val error: RecipeDetailError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause)
