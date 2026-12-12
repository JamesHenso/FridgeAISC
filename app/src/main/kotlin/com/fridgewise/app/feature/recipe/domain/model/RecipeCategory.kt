package com.fridgewise.app.feature.recipe.domain.model

/** One recipe row reduced to what the category screen needs (docs/contracts/F20_RECIPE_CATEGORIES.md §5.3). */
data class RecipeFacet(
    val name: String,
    val category: String,
    val method: String,
    val imageUrl: String?,
)

data class MethodCount(
    val method: String,
    val recipeCount: Int,
)

data class RecipeCategory(
    /** Trimmed DB value, used as the PostgREST filter. */
    val name: String,
    val recipeCount: Int,
    val coverImageUrl: String?,
    /** Methods present in this category, most recipes first (contract D5). */
    val methods: List<MethodCount>,
)

sealed interface RecipeCatalogError {
    data object Network : RecipeCatalogError

    data object Unauthorized : RecipeCatalogError

    data object Unknown : RecipeCatalogError
}

class RecipeCatalogException(
    val error: RecipeCatalogError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause)
