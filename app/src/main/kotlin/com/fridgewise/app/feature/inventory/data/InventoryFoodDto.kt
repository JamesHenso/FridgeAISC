package com.fridgewise.app.feature.inventory.data

import com.fridgewise.app.feature.ingredient.catalogImageUrl
import com.fridgewise.app.feature.ingredient.legacyIngredientAsset
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class IngredientSnapshotDto(
    val category: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
)

@Serializable
data class InventoryFoodDto(
    val id: String,
    @SerialName("fridge_id") val fridgeId: String,
    val name: String,
    @SerialName("raw_name") val rawName: String? = null,
    @SerialName("qty_display") val quantity: Double,
    @SerialName("unit_display") val unit: String,
    @SerialName("expiry_date") val expiryDate: String? = null,
    @SerialName("fallback_category") val fallbackCategory: String = "Khác",
    val ingredient: IngredientSnapshotDto? = null,
) {
    fun toDomain(): InventoryFood {
        val resolvedCategory = ingredient?.category?.takeIf { it.isNotBlank() } ?: fallbackCategory
        val rawImageUrl = ingredient?.imageUrl
        return InventoryFood(
            id = id,
            fridgeId = fridgeId,
            name = name,
            rawName = rawName,
            quantity = quantity,
            unit = unit,
            expiryDate = expiryDate?.let(LocalDate::parse),
            category = resolvedCategory,
            imageUrl = catalogImageUrl(rawImageUrl),
            imageAsset = legacyIngredientAsset(rawImageUrl),
        )
    }
}
