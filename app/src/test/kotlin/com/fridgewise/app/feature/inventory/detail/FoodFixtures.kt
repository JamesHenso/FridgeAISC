package com.fridgewise.app.feature.inventory.detail

import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.ConversionStatus
import com.fridgewise.app.feature.inventory.domain.ExpirySource
import com.fridgewise.app.feature.inventory.domain.FoodDetail
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodLot
import com.fridgewise.app.feature.inventory.domain.FoodMetadataUpdate
import com.fridgewise.app.feature.inventory.domain.FoodRepository
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.StockEvent
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.StockMutationRequest
import com.fridgewise.app.feature.inventory.domain.StockMutationResult
import kotlinx.coroutines.flow.MutableSharedFlow
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Contract §7.1 fixtures. */
object FoodFixtures {
    val today: LocalDate = LocalDate.of(2026, 11, 30)
    private val updated: Instant = Instant.parse("2026-11-29T10:00:00Z")

    fun qty(value: String): BigDecimal = BigDecimal(value).setScale(4)

    val yogurtActive =
        FoodLot(
            id = "yogurt",
            fridgeId = "fridge-1",
            name = "Sữa chua",
            category = "Sữa & chế phẩm",
            initialQty = qty("4"),
            qty = qty("2"),
            unit = "hộp",
            conversionStatus = ConversionStatus.EXACT,
            expiryDate = today.plusDays(2),
            expirySource = ExpirySource.USER_INPUT,
            purchasedAt = Instant.parse("2026-11-25T03:00:00Z"),
            priceVnd = 45_000,
            settledValueVnd = 22_500,
            status = FoodStatus.ACTIVE,
            updatedAt = updated,
        )

    val spinachExpired =
        yogurtActive.copy(
            id = "spinach",
            name = "Rau chân vịt",
            category = "Rau củ",
            initialQty = qty("1"),
            qty = qty("1"),
            unit = "bó",
            conversionStatus = ConversionStatus.UNKNOWN,
            expiryDate = today.minusDays(1),
            priceVnd = null,
            settledValueVnd = 0,
        )

    val riceNoExpiry =
        yogurtActive.copy(
            id = "rice",
            name = "Gạo",
            category = "Ngũ cốc",
            initialQty = qty("5"),
            qty = qty("2.5"),
            unit = "kg",
            expiryDate = null,
            expirySource = ExpirySource.NONE,
            priceVnd = null,
            settledValueVnd = 0,
        )

    val milkDiscarded =
        yogurtActive.copy(
            id = "milk",
            name = "Sữa tươi",
            initialQty = qty("1"),
            qty = qty("0"),
            status = FoodStatus.DISCARDED,
            settledValueVnd = 45_000,
        )

    val eventsYogurt =
        listOf(
            StockEvent("e3", StockEventType.CONSUME, qty("-1"), "hộp", null, null, updated),
            StockEvent("e2", StockEventType.CONSUME, qty("-1"), "hộp", "Trí", null, updated.minusSeconds(3600)),
            StockEvent("e1", StockEventType.PURCHASE, qty("4"), "hộp", "Trí", null, updated.minusSeconds(7200)),
        )

    fun detail(
        food: FoodLot = yogurtActive,
        role: FridgeRole = FridgeRole.EDITOR,
        events: List<StockEvent> = eventsYogurt,
    ) = FoodDetail(food, events, role, today)
}

class FakeFoodRepository(
    var detail: FoodDetail = FoodFixtures.detail(),
) : FoodRepository {
    override val inventoryChanges = MutableSharedFlow<String>()
    val stockCalls = mutableListOf<Triple<String, StockMutationRequest, String>>()
    val editCalls = mutableListOf<FoodEdit>()
    var detailLoads = 0
    var stockFailure: Exception? = null
    var editFailure: Exception? = null
    var loadFailure: Exception? = null
    var categories = listOf("Rau củ", "Sữa & chế phẩm", "Khác")

    override suspend fun getFoodDetail(foodId: String): FoodDetail {
        detailLoads++
        loadFailure?.let { throw it }
        return detail
    }

    override suspend fun updateDetails(
        foodId: String,
        edit: FoodEdit,
    ): FoodMetadataUpdate {
        editCalls += edit
        editFailure?.let { throw it }
        val food = detail.food
        return FoodMetadataUpdate(
            name = (edit as? FoodEdit.Rename)?.name ?: food.name,
            expiryDate =
                when (edit) {
                    is FoodEdit.SetExpiry -> edit.date
                    FoodEdit.ClearExpiry -> null
                    else -> food.expiryDate
                },
            expirySource = if (edit is FoodEdit.SetExpiry) ExpirySource.USER_INPUT else food.expirySource,
            category = (edit as? FoodEdit.SetCategory)?.category ?: food.category,
            priceVnd = (edit as? FoodEdit.SetPrice)?.priceVnd ?: food.priceVnd,
            status = food.status,
        )
    }

    override suspend fun changeStock(
        foodId: String,
        request: StockMutationRequest,
        idempotencyKey: String,
    ): StockMutationResult {
        stockCalls += Triple(foodId, request, idempotencyKey)
        stockFailure?.let { throw it }
        val food = detail.food
        val qty =
            when (request.action) {
                StockEventType.ADJUSTMENT_IN -> food.qty + request.delta
                else -> food.qty - request.delta
            }
        val status =
            when {
                qty.signum() > 0 -> FoodStatus.ACTIVE
                request.action == StockEventType.DISCARD -> FoodStatus.DISCARDED
                else -> FoodStatus.CONSUMED
            }
        return StockMutationResult(status, qty)
    }

    override suspend fun getCategories(): List<String> = categories
}
