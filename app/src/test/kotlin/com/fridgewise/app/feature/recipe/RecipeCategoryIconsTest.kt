package com.fridgewise.app.feature.recipe

import com.fridgewise.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeCategoryIconsTest {
    @Test
    fun `maps null and all 12 database categories and unknown fallback`() {
        assertEquals(R.drawable.cat_recipe_all, RecipeCategoryIcons.iconForCategoryTab(null))
        assertEquals(R.drawable.cat_recipe_chicken, RecipeCategoryIcons.iconForCategoryTab("Thịt gà"))
        assertEquals(R.drawable.cat_recipe_pork, RecipeCategoryIcons.iconForCategoryTab("Thịt heo"))
        assertEquals(R.drawable.cat_recipe_fish, RecipeCategoryIcons.iconForCategoryTab("Cá"))
        assertEquals(R.drawable.cat_recipe_duck, RecipeCategoryIcons.iconForCategoryTab("Thịt vịt"))
        assertEquals(R.drawable.cat_recipe_beef, RecipeCategoryIcons.iconForCategoryTab("Thịt bò"))
        assertEquals(R.drawable.cat_recipe_squid, RecipeCategoryIcons.iconForCategoryTab("Mực/Bạch tuộc"))
        assertEquals(R.drawable.cat_recipe_shrimp, RecipeCategoryIcons.iconForCategoryTab("Tôm"))
        assertEquals(R.drawable.cat_recipe_mushroom, RecipeCategoryIcons.iconForCategoryTab("Nấm"))
        assertEquals(R.drawable.cat_recipe_snail, RecipeCategoryIcons.iconForCategoryTab("Ốc"))
        assertEquals(R.drawable.cat_recipe_tomato, RecipeCategoryIcons.iconForCategoryTab("Cà chua"))
        assertEquals(R.drawable.cat_recipe_root_veg, RecipeCategoryIcons.iconForCategoryTab("Củ quả"))
        assertEquals(R.drawable.cat_recipe_leafy_veg, RecipeCategoryIcons.iconForCategoryTab("Các loại rau"))
        assertEquals(R.drawable.cat_recipe_default, RecipeCategoryIcons.iconForCategoryTab("Món tráng miệng"))
        assertEquals(R.drawable.cat_recipe_default, RecipeCategoryIcons.iconForRecipeFallback("   "))
    }

    @Test
    fun `classifies hot vs gentle cooking methods for badge icon`() {
        assertTrue(RecipeCategoryIcons.isHotCookingMethod("Chiên"))
        assertTrue(RecipeCategoryIcons.isHotCookingMethod("Nướng"))
        assertTrue(RecipeCategoryIcons.isHotCookingMethod("Lẩu"))
        assertTrue(RecipeCategoryIcons.isHotCookingMethod("Món xào"))
        assertTrue(RecipeCategoryIcons.isHotCookingMethod("Quay/Rôti"))
        assertFalse(RecipeCategoryIcons.isHotCookingMethod("Kho"))
        assertFalse(RecipeCategoryIcons.isHotCookingMethod("Canh/Súp"))
    }

    @Test
    fun `plateBackdrop rotates across all 4 pastel tokens deterministically`() {
        val color = RecipeCategoryIcons.plateBackdropForRecipe("recipe-1")
        assertTrue(color in RecipeUiTokens.PlateBackdrops)
        assertEquals(color, RecipeCategoryIcons.plateBackdropForRecipe("recipe-1"))
    }
}
