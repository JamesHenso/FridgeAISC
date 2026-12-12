package com.fridgewise.app.feature.ingredient

import androidx.annotation.DrawableRes
import com.fridgewise.app.R
import com.fridgewise.app.feature.recipe.data.RecipeSearchNormalizer

@DrawableRes
internal fun CatalogIngredient.localArtwork(): Int =
    resolveIngredientArtwork(
        name = name,
        imageAsset = imageAsset,
        category = category,
    )

@DrawableRes
internal fun resolveIngredientArtwork(
    name: String,
    imageAsset: String?,
    category: String? = null,
): Int {
    val nameKey = RecipeSearchNormalizer.normalize(name)
    if (nameKey == "ca chua" || nameKey == "ca chua bi" || nameKey == "ca chua beef") {
        return R.drawable.cat_recipe_tomato
    }
    return when (imageAsset) {
        "rau", "sa" -> {
            R.drawable.cat_recipe_leafy_veg
        }

        "trai_cay", "cu", "cu_qua", "ot" -> {
            R.drawable.cat_recipe_root_veg
        }

        "thit_bo", "bo" -> {
            R.drawable.cat_recipe_beef
        }

        "thit_heo", "heo", "ba_chi", "bap_chan_gio", "cha_bong_gion", "suon", "thit_dui", "xuong" -> {
            R.drawable.cat_recipe_pork
        }

        "thit_ga", "ga", "gia_cam" -> {
            R.drawable.cat_recipe_chicken
        }

        "thit_vit", "vit" -> {
            R.drawable.cat_recipe_duck
        }

        "ca", "ca_bien", "ca_nuoc_ngot" -> {
            R.drawable.cat_recipe_fish
        }

        "tom", "hai_san" -> {
            R.drawable.cat_recipe_shrimp
        }

        "muc", "bach_tuoc" -> {
            R.drawable.cat_recipe_squid
        }

        "oc" -> {
            R.drawable.cat_recipe_snail
        }

        "nam" -> {
            R.drawable.cat_recipe_mushroom
        }

        "hat_nem", "gia_vi", "duong", "mam_tom" -> {
            R.drawable.ic_recipe_utensils
        }

        "banh_trang", "bun" -> {
            R.drawable.cat_recipe_default
        }

        else -> {
            resolveArtworkByCategory(category)
        }
    }
}

@DrawableRes
private fun resolveArtworkByCategory(category: String?): Int =
    when (category?.trim()) {
        "Rau & quả dùng nấu ăn" -> R.drawable.cat_recipe_leafy_veg

        "Củ & gia vị tươi", "Trái cây" -> R.drawable.cat_recipe_root_veg

        "Nấm" -> R.drawable.cat_recipe_mushroom

        "Thịt bò & bê" -> R.drawable.cat_recipe_beef

        "Thịt heo", "Thịt chế biến", "Thịt khác" -> R.drawable.cat_recipe_pork

        "Thịt gia cầm" -> R.drawable.cat_recipe_chicken

        "Cá & hải sản" -> R.drawable.cat_recipe_fish

        "Gia vị & nước chấm", "Mắm", "Đường & chất tạo ngọt", "Dầu & mỡ" -> R.drawable.ic_recipe_utensils

        "Bánh & thực phẩm chế biến", "Bánh tráng", "Bún, mì & phở",
        "Đồ uống", "Sữa & phô mai", "Đậu phụ & thực phẩm chay", "Bơ & chất béo", "Trứng",
        -> R.drawable.cat_recipe_default

        else -> R.drawable.ic_recipe_ingredients
    }
