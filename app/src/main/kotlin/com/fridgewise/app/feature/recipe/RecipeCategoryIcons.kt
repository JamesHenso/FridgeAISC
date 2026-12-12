package com.fridgewise.app.feature.recipe

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.fridgewise.app.R

/**
 * Maps database `recipes.category` and `recipes.method` values to local 3D WebP / vector drawables
 * and rotating pastel plate backdrops.
 */
object RecipeCategoryIcons {
    private val categoryDrawables: Map<String, Int> =
        mapOf(
            "Thịt gà" to R.drawable.cat_recipe_chicken,
            "Thịt heo" to R.drawable.cat_recipe_pork,
            "Cá" to R.drawable.cat_recipe_fish,
            "Thịt vịt" to R.drawable.cat_recipe_duck,
            "Thịt bò" to R.drawable.cat_recipe_beef,
            "Mực/Bạch tuộc" to R.drawable.cat_recipe_squid,
            "Tôm" to R.drawable.cat_recipe_shrimp,
            "Nấm" to R.drawable.cat_recipe_mushroom,
            "Ốc" to R.drawable.cat_recipe_snail,
            "Cà chua" to R.drawable.cat_recipe_tomato,
            "Củ quả" to R.drawable.cat_recipe_root_veg,
            "Các loại rau" to R.drawable.cat_recipe_leafy_veg,
        )

    private val hotMethods: Set<String> =
        setOf(
            "Chiên",
            "Nướng",
            "Lẩu",
            "Món xào",
            "Quay/Rôti",
        )

    /** Returns the 3D WebP drawable for a category tab (`null` -> `"Tất cả"`). */
    @DrawableRes
    fun iconForCategoryTab(categoryName: String?): Int {
        if (categoryName == null) return R.drawable.cat_recipe_all
        return categoryDrawables[categoryName.trim()] ?: R.drawable.cat_recipe_default
    }

    /** Returns the fallback 3D WebP drawable when a dish card's `imageUrl` is null or fails to load. */
    @DrawableRes
    fun iconForRecipeFallback(categoryName: String): Int {
        val trimmed = categoryName.trim()
        if (trimmed.isEmpty()) return R.drawable.cat_recipe_default
        return categoryDrawables[trimmed] ?: R.drawable.cat_recipe_default
    }

    fun isHotCookingMethod(method: String): Boolean = method.trim() in hotMethods

    @DrawableRes
    fun methodIconRes(method: String): Int =
        if (isHotCookingMethod(method)) R.drawable.ic_recipe_flame else R.drawable.ic_recipe_utensils

    fun plateBackdropForRecipe(recipeId: String): Color {
        val palette = RecipeUiTokens.PlateBackdrops
        return palette[recipeId.hashCode().mod(palette.size)]
    }
}
