package com.fridgewise.app.feature.inventory

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import com.fridgewise.app.feature.ingredient.CatalogIngredient
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryFood

@Immutable
data class InventoryCategoryItem(
    val name: String,
    val itemCount: Int,
    @param:DrawableRes val iconRes: Int = InventoryCategoryIcons.iconForCategory(name),
)

internal fun InventoryFood.normalizedCategoryName(): String = category.trim().ifBlank { "Khác" }

internal fun deriveInventoryCategories(foods: List<InventoryFood>): List<InventoryCategoryItem> {
    val counts = foods.groupingBy { it.normalizedCategoryName() }.eachCount()
    return InventoryCategoryIcons.STANDARD_CATEGORIES
        .map { name ->
            InventoryCategoryItem(
                name = name,
                itemCount = counts[name] ?: 0,
                iconRes = InventoryCategoryIcons.iconForCategory(name),
            )
        }.sortedByDescending { it.itemCount }
}

sealed interface InventoryUiState {
    data object Loading : InventoryUiState

    data object EmptyNoFridges : InventoryUiState

    data class Error(
        val message: String,
        val requiresSignIn: Boolean = false,
    ) : InventoryUiState

    data class Content(
        val dashboard: InventoryDashboard,
        val filter: InventoryFilter = InventoryFilter.STOCK_OK,
        val query: String = "",
        val selectedCategory: String? = null,
        val categories: List<InventoryCategoryItem> = deriveInventoryCategories(dashboard.foods),
        val filteredFoods: List<InventoryFood> = dashboard.foods,
        val ingredientSearchResults: List<CatalogIngredient> = emptyList(),
        val isSearchingIngredients: Boolean = false,
        val ingredientSearchError: FoodError? = null,
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null,
    ) : InventoryUiState
}
