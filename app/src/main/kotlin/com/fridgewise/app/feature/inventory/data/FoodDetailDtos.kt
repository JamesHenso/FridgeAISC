package com.fridgewise.app.feature.inventory.data

import com.fridgewise.app.feature.ingredient.catalogImageUrl
import com.fridgewise.app.feature.ingredient.legacyIngredientAsset
import com.fridgewise.app.feature.inventory.domain.ConversionStatus
import com.fridgewise.app.feature.inventory.domain.DEFAULT_FOOD_CATEGORY
import com.fridgewise.app.feature.inventory.domain.ExpirySource
import com.fridgewise.app.feature.inventory.domain.FoodLot
import com.fridgewise.app.feature.inventory.domain.FoodMetadataUpdate
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.QUANTITY_MAX_SCALE
import com.fridgewise.app.feature.inventory.domain.StockEvent
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.StockMutationResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/** Transport DTOs for F23 (contract §5.3). Never leave the data layer. */
@Serializable
data class FoodDto(
    val id: String,
    @SerialName("fridge_id") val fridgeId: String,
    @SerialName("ingredient_id") val ingredientId: String? = null,
    val name: String,
    @SerialName("raw_name") val rawName: String? = null,
    @SerialName("fallback_category") val fallbackCategory: String? = null,
    @SerialName("initial_qty_display") val initialQtyDisplay: Double,
    @SerialName("qty_display") val qtyDisplay: Double,
    @SerialName("unit_display") val unitDisplay: String,
    @SerialName("conversion_status") val conversionStatus: String = "UNKNOWN",
    @SerialName("expiry_date") val expiryDate: String? = null,
    @SerialName("expiry_source") val expirySource: String = "NONE",
    @SerialName("purchased_at") val purchasedAt: String? = null,
    @SerialName("price_vnd") val priceVnd: Long? = null,
    @SerialName("settled_value_vnd") val settledValueVnd: Long = 0,
    val status: String,
    @SerialName("updated_at") val updatedAt: String,
    val ingredient: IngredientSnapshotDto? = null,
) {
    fun toDomain(): FoodLot {
        val rawImageUrl = ingredient?.imageUrl
        return FoodLot(
            id = id,
            fridgeId = fridgeId,
            name = name,
            category =
                fallbackCategory?.takeIf { it.isNotBlank() }
                    ?: ingredient?.category?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_FOOD_CATEGORY,
            initialQty = initialQtyDisplay.toQuantity(),
            qty = qtyDisplay.toQuantity(),
            unit = unitDisplay,
            conversionStatus = enumOrDefault(conversionStatus, ConversionStatus.UNKNOWN),
            expiryDate = expiryDate?.let(LocalDate::parse),
            expirySource = enumOrDefault(expirySource, ExpirySource.NONE),
            purchasedAt = purchasedAt?.let(::parseInstant),
            priceVnd = priceVnd,
            settledValueVnd = settledValueVnd,
            status = enumOrDefault(status, FoodStatus.ACTIVE),
            updatedAt = parseInstant(updatedAt),
            imageUrl = catalogImageUrl(rawImageUrl),
            imageAsset = legacyIngredientAsset(rawImageUrl),
        )
    }
}

@Serializable
data class StockEventDto(
    val id: String,
    @SerialName("event_type") val eventType: String,
    @SerialName("delta_qty_display") val deltaQtyDisplay: Double,
    @SerialName("unit_display") val unitDisplay: String,
    @SerialName("actor_id") val actorId: String? = null,
    val reason: String? = null,
    @SerialName("created_at") val createdAt: String,
) {
    fun toDomain(memberNames: Map<String, String>): StockEvent? {
        val type = StockEventType.entries.firstOrNull { it.name == eventType } ?: return null
        return StockEvent(
            id = id,
            type = type,
            deltaQty = deltaQtyDisplay.toQuantity(),
            unit = unitDisplay,
            actorName = actorId?.let(memberNames::get),
            reason = reason,
            createdAt = parseInstant(createdAt),
        )
    }
}

@Serializable
data class FridgeMemberDto(
    @SerialName("user_id") val userId: String,
    val name: String? = null,
)

@Serializable
data class IngredientCategoryDto(
    val category: String? = null,
)

@Serializable
data class FoodMetadataUpdateDto(
    val name: String,
    @SerialName("expiry_date") val expiryDate: String? = null,
    @SerialName("expiry_source") val expirySource: String = "NONE",
    @SerialName("fallback_category") val fallbackCategory: String? = null,
    @SerialName("price_vnd") val priceVnd: Long? = null,
    val status: String,
) {
    fun toDomain(previousPrice: Long?): FoodMetadataUpdate =
        FoodMetadataUpdate(
            name = name,
            expiryDate = expiryDate?.let(LocalDate::parse),
            expirySource = enumOrDefault(expirySource, ExpirySource.NONE),
            category = fallbackCategory?.takeIf { it.isNotBlank() } ?: DEFAULT_FOOD_CATEGORY,
            // Older servers (before migration 20261130000001) do not return price_vnd.
            priceVnd = priceVnd ?: previousPrice,
            status = enumOrDefault(status, FoodStatus.ACTIVE),
        )
}

@Serializable
data class StockMutationDto(
    val status: String,
    @SerialName("qty_display") val qtyDisplay: Double,
) {
    fun toDomain(): StockMutationResult =
        StockMutationResult(enumOrDefault(status, FoodStatus.ACTIVE), qtyDisplay.toQuantity())
}

internal fun Double.toQuantity(): BigDecimal =
    BigDecimal.valueOf(this).setScale(QUANTITY_MAX_SCALE, RoundingMode.HALF_UP)

private inline fun <reified T : Enum<T>> enumOrDefault(
    raw: String?,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == raw } ?: default

private fun parseInstant(raw: String): Instant =
    runCatching {
        OffsetDateTime.parse(raw).toInstant()
    }.getOrElse { Instant.parse(raw) }
