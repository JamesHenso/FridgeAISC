package com.fridgewise.app.feature.inventory

import androidx.annotation.DrawableRes
import com.fridgewise.app.R

/**
 * Canonical inventory categories matching `ingredients.category` in Supabase
 * and their local Vector Drawable icons converted from downloaded SVGs.
 */
object InventoryCategoryIcons {
    val STANDARD_CATEGORIES: List<String> =
        listOf(
            "Rau củ",
            "Trái cây",
            "Thịt, cá & trứng",
            "Sữa & chế phẩm",
            "Gạo, bột & ngũ cốc",
            "Bún, mì, phở & bánh tráng",
            "Gia vị & nước chấm",
            "Dầu & mỡ",
            "Đậu, hạt & đồ chay",
            "Đồ uống",
            "Món ăn sẵn",
            "Khác",
        )

    private val categoryDrawables: Map<String, Int> =
        mapOf(
            "Rau củ" to R.drawable.ic_inventory_cat_vegetables,
            "Trái cây" to R.drawable.ic_inventory_cat_fruits,
            "Thịt, cá & trứng" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Sữa & chế phẩm" to R.drawable.ic_inventory_cat_dairy,
            "Gạo, bột & ngũ cốc" to R.drawable.ic_inventory_cat_grains,
            "Bún, mì, phở & bánh tráng" to R.drawable.ic_inventory_cat_noodles,
            "Gia vị & nước chấm" to R.drawable.ic_inventory_cat_spices,
            "Dầu & mỡ" to R.drawable.ic_inventory_cat_oils_fats,
            "Đậu, hạt & đồ chay" to R.drawable.ic_inventory_cat_beans_nuts,
            "Đồ uống" to R.drawable.ic_inventory_cat_beverages,
            "Món ăn sẵn" to R.drawable.ic_inventory_cat_ready_meals,
            "Khác" to R.drawable.ic_inventory_cat_other,
            // Legacy catalog aliases for compatibility with historical rows.
            "Rau & quả dùng nấu ăn" to R.drawable.ic_inventory_cat_vegetables,
            "Củ & gia vị tươi" to R.drawable.ic_inventory_cat_vegetables,
            "Nấm" to R.drawable.ic_inventory_cat_vegetables,
            "Thịt bò & bê" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Thịt heo" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Thịt gia cầm" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Thịt chế biến" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Thịt khác" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Cá & hải sản" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Trứng" to R.drawable.ic_inventory_cat_meat_seafood_eggs,
            "Sữa & phô mai" to R.drawable.ic_inventory_cat_dairy,
            "Bơ & chất béo" to R.drawable.ic_inventory_cat_oils_fats,
            "Mắm" to R.drawable.ic_inventory_cat_spices,
            "Đường & chất tạo ngọt" to R.drawable.ic_inventory_cat_spices,
            "Bún, mì & phở" to R.drawable.ic_inventory_cat_noodles,
            "Bánh tráng" to R.drawable.ic_inventory_cat_noodles,
            "Bánh & thực phẩm chế biến" to R.drawable.ic_inventory_cat_ready_meals,
            "Đậu phụ & thực phẩm chay" to R.drawable.ic_inventory_cat_beans_nuts,
        )

    /** Returns the Vector Drawable resource for an inventory category name. */
    @DrawableRes
    fun iconForCategory(categoryName: String): Int =
        categoryDrawables[categoryName.trim()] ?: R.drawable.ic_inventory_cat_other
}
