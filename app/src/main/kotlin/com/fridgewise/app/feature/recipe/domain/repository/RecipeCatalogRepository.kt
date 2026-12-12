package com.fridgewise.app.feature.recipe.domain.repository

import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet

/** Read-only catalog access for F20. Implementations throw [com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException]. */
interface RecipeCatalogRepository {
    suspend fun getCatalogFacets(): List<RecipeFacet>

    suspend fun getRecipesByCategory(
        category: String,
        method: String?,
        offset: Long,
        limit: Int,
    ): RecipePage
}
