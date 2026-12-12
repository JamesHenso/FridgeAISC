package com.fridgewise.app.feature.inventory

import androidx.compose.runtime.Immutable
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryFood

@Immutable
data class InventoryCategoryItem(
    val name: String,
    val itemCount: Int,
    val representativeFood: InventoryFood,
)

internal fun InventoryFood.normalizedCategoryName(): String = category.trim().ifBlank { "Khác" }

internal fun deriveInventoryCategories(foods: List<InventoryFood>): List<InventoryCategoryItem> {
    if (foods.isEmpty()) return emptyList()
    return foods
        .groupBy { it.normalizedCategoryName() }
        .map { (name, items) ->
            val representative = items.firstOrNull { !it.imageUrl.isNullOrBlank() } ?: items.first()
            InventoryCategoryItem(
                name = name,
                itemCount = items.size,
                representativeFood = representative,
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
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null,
    ) : InventoryUiState
}
