package com.fridgewise.app.feature.recipe.domain.model

data class RecipeIngredientItem(
    val id: String = "",
    val name: String,
    val quantityText: String? = null,
    val unitText: String? = null,
    val isEstimate: Boolean = false,
    val sortOrder: Int = 0,
    val ingredientId: String = "",
    val quantityNum: Double? = null,
    val imageUrl: String? = null,
    val imageAsset: String? = null,
    val category: String? = null,
) {
    /**
     * Combines non-empty [quantityText] and [unitText] for display, returning `null`
     * when [isEstimate] is true or no concrete quantity exists so UI can render `"Vừa đủ"`.
     */
    fun formattedQuantity(): String? {
        if (isEstimate) return null
        val qty = quantityText?.trim()?.takeIf { it.isNotEmpty() }
        val unit = unitText?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            qty != null && unit != null -> "$qty $unit"
            qty != null -> qty
            else -> null
        }
    }
}

data class Recipe(
    val id: String = "",
    val name: String = "",
    val cookingMethod: String = "",
    val description: String = "",
    val ingredients: List<String> = emptyList(),
    val instructions: List<String> = emptyList(),
    val imageUrl: String? = null,
    val cookingTimeMinutes: Int = 0,
    val servings: Int = 0,
    val difficulty: String? = null,
    val category: String = "",
    val videoId: String? = null,
    val videoUrl: String? = null,
    val preparation: String = "",
    val servingText: String = "",
    val ingredientItems: List<RecipeIngredientItem> = emptyList(),
) {
    fun resolvedVideoUrl(): String? =
        videoUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: videoId?.trim()?.takeIf { it.isNotEmpty() }?.let { "https://www.youtube.com/watch?v=$it" }

    val hasVideo: Boolean
        get() = resolvedVideoUrl() != null
}
