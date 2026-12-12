package com.fridgewise.app.feature.ingredient

data class CatalogIngredient(
    val id: String,
    val name: String,
    val category: String,
    val imageUrl: String?,
    val baseUnit: String,
    val imageAsset: String? = null,
)

data class CatalogPage<T>(
    val items: List<T>,
    val hasMore: Boolean,
)

interface IngredientRepository {
    suspend fun search(
        query: String,
        offset: Int,
    ): CatalogPage<CatalogIngredient>
}
