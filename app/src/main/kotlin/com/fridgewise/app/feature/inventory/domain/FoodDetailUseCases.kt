package com.fridgewise.app.feature.inventory.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** D9: one expiry rule shared with the F05 dashboard (fixed 3-day threshold). */
class CalculateExpiryStatusUseCase
    @Inject
    constructor() {
        operator fun invoke(
            expiryDate: LocalDate?,
            today: LocalDate,
            thresholdDays: Int = INVENTORY_EXPIRY_THRESHOLD_DAYS,
        ): ExpiryStatus {
            if (expiryDate == null) return ExpiryStatus.NoDate
            val days = ChronoUnit.DAYS.between(today, expiryDate).toInt()
            return when {
                days < 0 -> ExpiryStatus.Expired(-days)
                days == 0 -> ExpiryStatus.UseToday
                days <= thresholdDays -> ExpiryStatus.ExpiringSoon(days)
                else -> ExpiryStatus.Fresh(days)
            }
        }
    }

class GetFoodDetailUseCase
    @Inject
    constructor(
        private val repository: FoodRepository,
    ) {
        suspend operator fun invoke(foodId: String): FoodDetail = repository.getFoodDetail(foodId)
    }

class GetFoodCategoriesUseCase
    @Inject
    constructor(
        private val repository: FoodRepository,
    ) {
        suspend operator fun invoke(): List<String> = repository.getCategories()
    }

class UpdateFoodDetailsUseCase
    @Inject
    constructor(
        private val repository: FoodRepository,
    ) {
        suspend operator fun invoke(
            food: FoodLot,
            edit: FoodEdit,
        ): FoodMetadataUpdate {
            if (food.status != FoodStatus.ACTIVE) throw FoodError.NotActive()
            val clean = validate(food, edit)
            return repository.updateDetails(food.id, clean)
        }

        /** Returns the edit to send, or throws [FoodError.Validation] (E9) without calling the server. */
        fun validate(
            food: FoodLot,
            edit: FoodEdit,
        ): FoodEdit =
            when (edit) {
                is FoodEdit.Rename -> {
                    val name = edit.name.trim()
                    when {
                        name.isEmpty() -> throw FoodError.Validation("Tên không được để trống")
                        name.length > FOOD_NAME_MAX_LENGTH -> throw FoodError.Validation("Tên tối đa 255 ký tự")
                        name == food.name -> throw FoodError.Validation("Không có thay đổi")
                        else -> FoodEdit.Rename(name)
                    }
                }

                is FoodEdit.SetExpiry -> {
                    if (edit.date == food.expiryDate && food.expirySource == ExpirySource.USER_INPUT) {
                        throw FoodError.Validation("Không có thay đổi")
                    }
                    edit
                }

                FoodEdit.ClearExpiry -> {
                    if (food.expiryDate == null) throw FoodError.Validation("Không có thay đổi")
                    edit
                }

                is FoodEdit.SetCategory -> {
                    val category = edit.category.trim()
                    when {
                        category.isEmpty() -> throw FoodError.Validation("Chọn một nhóm")
                        category == food.category -> throw FoodError.Validation("Không có thay đổi")
                        else -> FoodEdit.SetCategory(category)
                    }
                }

                is FoodEdit.SetPrice -> {
                    when {
                        !food.isPriceEditable -> throw FoodError.PriceLocked()
                        edit.priceVnd < 0 -> throw FoodError.Validation("Giá không hợp lệ")
                        edit.priceVnd == food.priceVnd -> throw FoodError.Validation("Không có thay đổi")
                        else -> edit
                    }
                }
            }
    }

class ChangeFoodStockUseCase
    @Inject
    constructor(
        private val repository: FoodRepository,
    ) {
        suspend operator fun invoke(
            food: FoodLot,
            change: StockChange,
            idempotencyKey: String,
        ): StockMutationResult = repository.changeStock(food.id, toRequest(food, change), idempotencyKey)

        /** D3–D5 + E3/E7/E8: maps a user intent to the exact `mutate_food_stock` payload, or throws. */
        fun toRequest(
            food: FoodLot,
            change: StockChange,
        ): StockMutationRequest = stockMutationRequest(food, change)

        companion object {
            const val RECOUNT_REASON = "RECOUNT"
        }
    }

/** Pure form of [ChangeFoodStockUseCase.toRequest]; the stock sheet also calls it to validate while the user types (F23-C). */
fun stockMutationRequest(
    food: FoodLot,
    change: StockChange,
): StockMutationRequest {
    when (change) {
        is StockChange.Consume -> {
            if (food.status != FoodStatus.ACTIVE) throw FoodError.NotActive()
            requireValidAmount(change.amount)
            if (change.amount > food.qty) {
                throw FoodError.Validation(
                    "Chỉ còn ${food.qty.toPlainQuantity()} ${food.unit} — nhập tối đa ${food.qty.toPlainQuantity()}",
                )
            }
            return StockMutationRequest(StockEventType.CONSUME, change.amount, null)
        }

        is StockChange.Recount -> {
            if (food.status != FoodStatus.ACTIVE) throw FoodError.NotActive()
            if (change.newQty.signum() == 0) {
                throw FoodError.Validation("Muốn hết lô, hãy dùng \"Đã dùng hết\" hoặc \"Bỏ đi\"")
            }
            requireValidAmount(change.newQty)
            val delta = change.newQty.subtract(food.qty)
            return when (delta.signum()) {
                0 -> {
                    throw FoodError.Validation("Không có thay đổi")
                }

                1 -> {
                    StockMutationRequest(
                        StockEventType.ADJUSTMENT_IN,
                        delta,
                        ChangeFoodStockUseCase.RECOUNT_REASON,
                    )
                }

                else -> {
                    StockMutationRequest(
                        StockEventType.ADJUSTMENT_OUT,
                        delta.negate(),
                        ChangeFoodStockUseCase.RECOUNT_REASON,
                    )
                }
            }
        }

        is StockChange.Discard -> {
            if (food.status != FoodStatus.ACTIVE) throw FoodError.NotActive()
            val note = change.note?.trim().orEmpty()
            if (note.length > DISCARD_NOTE_MAX_LENGTH) throw FoodError.Validation("Ghi chú tối đa 200 ký tự")
            val reason =
                when {
                    change.reason != DiscardReason.OTHER -> change.reason.code
                    note.isEmpty() -> throw FoodError.Validation("Nhập lý do bỏ đi")
                    else -> "${DiscardReason.OTHER.code}: $note"
                }
            return StockMutationRequest(StockEventType.DISCARD, food.qty, reason)
        }
    }
}

private fun requireValidAmount(amount: BigDecimal) {
    if (amount.signum() <= 0) throw FoodError.Validation("Nhập số lớn hơn 0")
    if (amount.stripTrailingZeros().scale() > QUANTITY_MAX_SCALE) {
        throw FoodError.Validation("Tối đa 4 chữ số thập phân")
    }
}

/** "2.5000" → "2.5", "4.0000" → "4". */
fun BigDecimal.toPlainQuantity(): String = stripTrailingZeros().toPlainString()
