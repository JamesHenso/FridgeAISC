package com.fridgewise.app.feature.inventory.detail

import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.ExpiryStatus
import com.fridgewise.app.feature.inventory.domain.FoodLot
import com.fridgewise.app.feature.inventory.domain.StockEvent
import java.time.LocalDate

/** [STOCK] opens the quantity sheet on "Đã dùng", [RECOUNT] on "Sửa số lượng". */
enum class FoodSheet { NAME, EXPIRY, CATEGORY, PRICE, STOCK, RECOUNT, DISCARD }

enum class ReadOnlyReason { VIEWER, CONSUMED, DISCARDED }

sealed interface FoodDetailUiState {
    data object Loading : FoodDetailUiState

    data class Content(
        val food: FoodLot,
        val expiry: ExpiryStatus,
        val events: List<StockEvent>,
        val today: LocalDate,
        val role: FridgeRole,
        /** Role OWNER/EDITOR and lot ACTIVE (D7, D8). */
        val canEdit: Boolean,
        val readOnlyReason: ReadOnlyReason?,
        val activeSheet: FoodSheet? = null,
        val isSubmitting: Boolean = false,
        /** Inline error under the open sheet (validation, or "Chưa lưu được" after a network failure). */
        val sheetError: String? = null,
        /** True after a network failure on a stock change: "Thử lại" re-sends with the same key (E4). */
        val canRetrySubmit: Boolean = false,
        val categories: List<String> = emptyList(),
        val isRefreshing: Boolean = false,
    ) : FoodDetailUiState

    data class Error(
        val message: String,
        val requiresSignIn: Boolean = false,
        val canRetry: Boolean = true,
    ) : FoodDetailUiState
}

sealed interface FoodDetailEffect {
    data class ShowMessage(
        val message: String,
    ) : FoodDetailEffect
}
