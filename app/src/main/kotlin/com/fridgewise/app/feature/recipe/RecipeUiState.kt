package com.fridgewise.app.feature.recipe

import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.domain.model.Recipe

sealed interface RecipeUiState {
    data object Initial : RecipeUiState

    data object Loading : RecipeUiState

    data class Content(
        val recipes: List<Recipe>,
        val hasMore: Boolean,
    ) : RecipeUiState

    data class Empty(
        val query: String,
    ) : RecipeUiState

    data class Error(
        val message: UiText,
        val requiresSignIn: Boolean = false,
    ) : RecipeUiState

    data class LoadingMore(
        val recipes: List<Recipe>,
        val hasMore: Boolean,
    ) : RecipeUiState

    data class PaginationError(
        val recipes: List<Recipe>,
        val hasMore: Boolean,
        val message: UiText,
    ) : RecipeUiState
}
