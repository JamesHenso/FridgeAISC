package com.fridgewise.app.feature.inventory.domain

import com.fridgewise.app.domain.model.FridgeRole
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** FW-F23: models for the lot detail / edit screen (contract `docs/contracts/F23_FOOD_DETAIL_EDIT.md` §5.4). */
enum class FoodStatus { ACTIVE, CONSUMED, DISCARDED }

enum class ExpirySource { LABEL, USER_INPUT, ESTIMATED, NONE }

enum class ConversionStatus { EXACT, ESTIMATED, UNKNOWN }

enum class StockEventType { PURCHASE, CONSUME, DISCARD, ADJUSTMENT_IN, ADJUSTMENT_OUT }

enum class DiscardReason(
    val code: String,
) {
    SPOILED("SPOILED"),
    EXPIRED("EXPIRED"),
    UNUSED("UNUSED"),
    OTHER("OTHER"),
}

sealed interface ExpiryStatus {
    data object NoDate : ExpiryStatus

    data class Expired(
        val daysAgo: Int,
    ) : ExpiryStatus

    data object UseToday : ExpiryStatus

    data class ExpiringSoon(
        val daysLeft: Int,
    ) : ExpiryStatus

    data class Fresh(
        val daysLeft: Int,
    ) : ExpiryStatus
}

data class FoodLot(
    val id: String,
    val fridgeId: String,
    val name: String,
    val category: String,
    val initialQty: BigDecimal,
    val qty: BigDecimal,
    val unit: String,
    val conversionStatus: ConversionStatus,
    val expiryDate: LocalDate?,
    val expirySource: ExpirySource,
    val purchasedAt: Instant?,
    val priceVnd: Long?,
    val settledValueVnd: Long,
    val status: FoodStatus,
    val updatedAt: Instant,
    val imageUrl: String? = null,
    val imageAsset: String? = null,
) {
    /** `price_vnd - settled_value_vnd`, `null` when the lot has no price (E13). */
    val remainingValueVnd: Long?
        get() = priceVnd?.let { (it - settledValueVnd).coerceAtLeast(0) }

    /** §9 Q1: price can only change before any part of the lot has been consumed or discarded. */
    val isPriceEditable: Boolean
        get() = status == FoodStatus.ACTIVE && settledValueVnd == 0L
}

data class StockEvent(
    val id: String,
    val type: StockEventType,
    val deltaQty: BigDecimal,
    val unit: String,
    /** `null` = actor is no longer a member of the fridge ("Thành viên cũ", E12). */
    val actorName: String?,
    val reason: String?,
    val createdAt: Instant,
)

data class FoodDetail(
    val food: FoodLot,
    val events: List<StockEvent>,
    val role: FridgeRole,
    val today: LocalDate,
)

sealed interface FoodEdit {
    data class Rename(
        val name: String,
    ) : FoodEdit

    /** Always sent with `expiry_source = USER_INPUT`. */
    data class SetExpiry(
        val date: LocalDate,
    ) : FoodEdit

    data object ClearExpiry : FoodEdit

    data class SetCategory(
        val category: String,
    ) : FoodEdit

    data class SetPrice(
        val priceVnd: Long,
    ) : FoodEdit
}

sealed interface StockChange {
    data class Consume(
        val amount: BigDecimal,
    ) : StockChange

    /** Correct the counted quantity; mapped to `ADJUSTMENT_IN`/`ADJUSTMENT_OUT`. */
    data class Recount(
        val newQty: BigDecimal,
    ) : StockChange

    data class Discard(
        val reason: DiscardReason,
        val note: String?,
    ) : StockChange
}

/** Exact payload sent to `mutate_food_stock` once a [StockChange] has been validated. */
data class StockMutationRequest(
    val action: StockEventType,
    val delta: BigDecimal,
    val reason: String?,
)

/** Result of `update_food_details`. */
data class FoodMetadataUpdate(
    val name: String,
    val expiryDate: LocalDate?,
    val expirySource: ExpirySource,
    val category: String,
    val priceVnd: Long?,
    val status: FoodStatus,
)

/** Result of `mutate_food_stock`. */
data class StockMutationResult(
    val status: FoodStatus,
    val qty: BigDecimal,
)

sealed class FoodError(
    override val message: String,
) : Exception(message) {
    class Unauthorized : FoodError("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")

    class Forbidden : FoodError("Bạn không có quyền sửa tủ này.")

    class NotFound : FoodError("Không tìm thấy thực phẩm này.")

    class NotActive : FoodError("Lô này đã dùng hết hoặc đã bỏ đi.")

    class InsufficientStock : FoodError("Lượng trong tủ vừa thay đổi.")

    class Conflict : FoodError("Thao tác bị trùng, vui lòng thử lại.")

    class PriceLocked : FoodError("Không sửa được giá vì lô đã được dùng hoặc bỏ một phần.")

    class PriceNotSupported : FoodError("Máy chủ chưa hỗ trợ sửa giá. Hãy thử lại sau.")

    class Validation(
        message: String = "Dữ liệu không hợp lệ.",
    ) : FoodError(message)

    class Network : FoodError("Không có kết nối. Thử lại.")

    class Unknown : FoodError("Đã có lỗi xảy ra.")
}

interface FoodRepository {
    /** Emits the fridge id whenever a lot changes, so the dashboard (F05) can refresh (D10). */
    val inventoryChanges: Flow<String>

    suspend fun getFoodDetail(foodId: String): FoodDetail

    suspend fun updateDetails(
        foodId: String,
        edit: FoodEdit,
    ): FoodMetadataUpdate

    suspend fun changeStock(
        foodId: String,
        request: StockMutationRequest,
        idempotencyKey: String,
    ): StockMutationResult

    /** Standard group names for `fallback_category` (§9 Q5): ingredient catalog categories + "Khác". */
    suspend fun getCategories(): List<String>
}

const val DEFAULT_FOOD_CATEGORY = "Khác"
const val FOOD_NAME_MAX_LENGTH = 255
const val DISCARD_NOTE_MAX_LENGTH = 200
const val QUANTITY_MAX_SCALE = 4
const val STOCK_EVENT_PAGE_SIZE = 20
