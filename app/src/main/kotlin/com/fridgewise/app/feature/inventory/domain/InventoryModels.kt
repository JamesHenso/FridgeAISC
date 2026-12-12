package com.fridgewise.app.feature.inventory.domain

import com.fridgewise.app.domain.model.Fridge
import java.math.BigDecimal
import java.time.LocalDate

enum class InventoryFilter {
    STOCK_OK,
    USE_TODAY,
    EXPIRING_SOON,
    EXPIRED,
}

data class InventoryFood(
    val id: String,
    val fridgeId: String,
    val name: String,
    val rawName: String?,
    val quantity: Double,
    val unit: String,
    val expiryDate: LocalDate?,
    val category: String = "Khác",
    val imageUrl: String? = null,
    val imageAsset: String? = null,
)

data class InventorySummary(
    val total: Int,
    val stockOk: Int,
    val useToday: Int,
    val expiringSoon: Int,
    val expired: Int,
    val asOfDate: LocalDate,
    val thresholdDays: Int,
)

data class InventoryDashboard(
    val fridge: Fridge,
    val summary: InventorySummary,
    val foods: List<InventoryFood>,
)

interface InventoryRepository {
    suspend fun loadDashboard(): InventoryDashboard

    suspend fun addManualFood(
        fridgeId: String,
        food: ManualFood,
        idempotencyKey: String,
    )
}

data class ManualFood(
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val expiryDate: LocalDate?,
    val price: Long?,
)

const val INVENTORY_EXPIRY_THRESHOLD_DAYS = 3

class NoAccessibleFridgesException : IllegalStateException()

fun InventoryFood.matches(
    filter: InventoryFilter,
    today: LocalDate,
    thresholdDays: Int,
): Boolean {
    val expiry = expiryDate
    return when (filter) {
        InventoryFilter.STOCK_OK -> {
            expiry == null || expiry.isAfter(today.plusDays(thresholdDays.toLong()))
        }

        InventoryFilter.USE_TODAY -> {
            expiry == today
        }

        InventoryFilter.EXPIRING_SOON -> {
            expiry != null && expiry.isAfter(today) &&
                !expiry.isAfter(today.plusDays(thresholdDays.toLong()))
        }

        InventoryFilter.EXPIRED -> {
            expiry != null && expiry.isBefore(today)
        }
    }
}
