package com.fridgewise.app.feature.intake

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanReviewSummary
import com.fridgewise.app.domain.model.ScanSkipReason
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import java.util.Locale
import kotlin.math.roundToLong

class DebugScanBridgeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var uiState by remember { mutableStateOf(initialDebugState()) }

            fun updateItems(transform: (List<ScanItem>) -> List<ScanItem>) {
                val review = uiState.review ?: return
                val nextItems = transform(review.items)
                val lineTotal =
                    nextItems
                        .filter { it.reviewStatus != ScanItemReviewStatus.SKIPPED }
                        .sumOf { it.priceVnd ?: 0L }
                val delta = review.receiptTotalVnd?.let { lineTotal - it }
                uiState =
                    uiState.copy(
                        bridgeError = null,
                        review =
                            review.copy(
                                items = nextItems,
                                receiptLineTotalVnd = lineTotal,
                                reconciliationDeltaVnd = delta,
                                summary =
                                    ScanReviewSummary(
                                        totalItems = nextItems.size,
                                        pendingCount =
                                            nextItems.count { it.reviewStatus == ScanItemReviewStatus.PENDING },
                                        approvedCount =
                                            nextItems.count { it.reviewStatus == ScanItemReviewStatus.APPROVED },
                                        skippedCount =
                                            nextItems.count { it.reviewStatus == ScanItemReviewStatus.SKIPPED },
                                    ),
                            ),
                    )
            }

            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state = uiState,
                    onBack = { finish() },
                    onUpdateLabelForm = {},
                    onToggleReceiptItemSkip = { target ->
                        updateItems { items ->
                            items.map { item ->
                                if (item.id != target.id) {
                                    item
                                } else if (item.reviewStatus == ScanItemReviewStatus.SKIPPED) {
                                    item.copy(
                                        reviewStatus = ScanItemReviewStatus.APPROVED,
                                        skipReason = null,
                                    )
                                } else {
                                    item.copy(
                                        reviewStatus = ScanItemReviewStatus.SKIPPED,
                                        skipReason = ScanSkipReason.USER_SKIPPED,
                                    )
                                }
                            }
                        }
                    },
                    onStepReceiptItemQty = { target, deltaSteps ->
                        val (step, minQty) =
                            when (target.unitDisplay?.trim()?.lowercase(Locale.ROOT)) {
                                "g", "ml" -> 100.0 to 50.0
                                "kg", "lít", "lit", "l" -> 0.5 to 0.5
                                else -> 1.0 to 1.0
                            }
                        val currentQty = target.qtyDisplay ?: minQty
                        val nextQty = (currentQty + deltaSteps * step).coerceAtLeast(minQty)
                        if (nextQty != currentQty) {
                            val nextPrice =
                                if (target.priceVnd != null && currentQty > 0.0) {
                                    ((target.priceVnd.toDouble() / currentQty) * nextQty).roundToLong()
                                } else {
                                    target.priceVnd
                                }
                            updateItems { items ->
                                items.map { item ->
                                    if (item.id == target.id) {
                                        item.copy(
                                            qtyDisplay = nextQty,
                                            priceVnd = nextPrice,
                                            reviewStatus = ScanItemReviewStatus.APPROVED,
                                            skipReason = null,
                                        )
                                    } else {
                                        item
                                    }
                                }
                            }
                        }
                    },
                    onOpenReceiptItemEditor = { itemId ->
                        uiState = uiState.copy(editingReceiptItemId = itemId, bridgeError = null)
                    },
                    onSaveReceiptItemEdit = { target, name, qtyText, unit, priceText, expiryDate ->
                        val parsedQty = qtyText.trim().replace(',', '.').toDoubleOrNull()
                        val cleanName = name.trim()
                        val cleanUnit = unit.trim()
                        val parsedPrice = priceText.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
                        val cleanExpiry = expiryDate?.trim()?.takeIf { it.isNotEmpty() }
                        val nextExpirySource =
                            when {
                                cleanExpiry == null -> ScanExpirySource.NONE
                                cleanExpiry == target.expiryDate -> target.expirySource
                                else -> ScanExpirySource.USER_INPUT
                            }
                        if (cleanName.isNotEmpty() && parsedQty != null && parsedQty > 0.0 && cleanUnit.isNotEmpty()) {
                            updateItems { items ->
                                items.map { item ->
                                    if (item.id == target.id) {
                                        item.copy(
                                            name = cleanName,
                                            qtyDisplay = parsedQty,
                                            unitDisplay = cleanUnit,
                                            expiryDate = cleanExpiry,
                                            expirySource = nextExpirySource,
                                            priceVnd = parsedPrice ?: item.priceVnd,
                                            reviewStatus = ScanItemReviewStatus.APPROVED,
                                            skipReason = null,
                                        )
                                    } else {
                                        item
                                    }
                                }
                            }
                            uiState = uiState.copy(editingReceiptItemId = null)
                        } else {
                            uiState =
                                uiState.copy(
                                    bridgeError = "Vui lòng nhập tên món, số lượng > 0 và đơn vị hợp lệ.",
                                )
                        }
                    },
                    onConfirm = {},
                )
            }
        }
    }

    private fun initialDebugState(): ScanFlowUiState {
        val items =
            listOf(
                mockItem("dbg-1", 1, "Cam vàng Úc", 2.0, "quả", 45_000L, "2026-12-08"),
                mockItem("dbg-2", 2, "Thịt heo xay MEATDeli", 400.0, "g", 58_000L, "2026-12-05"),
                mockItem("dbg-3", 3, "Thịt ba rọi rút sườn", 500.0, "g", 85_000L, "2026-12-06"),
                mockItem(
                    "dbg-4",
                    4,
                    "Phi lê ức gà tươi",
                    350.0,
                    "g",
                    49_000L,
                    "2026-12-15",
                    reviewStatus = ScanItemReviewStatus.PENDING,
                ),
                mockItem("dbg-5", 5, "Cải bó xôi hữu cơ", 300.0, "g", 28_000L, "2026-12-04"),
            )
        val total = items.sumOf { it.priceVnd ?: 0L }
        return ScanFlowUiState(
            fridgeId = "debug-fridge",
            fridgeName = "Tủ bếp chính",
            sourceType = ScanSourceType.RECEIPT,
            step = ScanFlowStep.BRIDGE_CONFIRM,
            activeScanId = "debug-scan-1",
            review =
                ScanReview(
                    id = "debug-scan-1",
                    fridgeId = "debug-fridge",
                    sourceType = ScanSourceType.RECEIPT,
                    status = ScanStatus.NEEDS_REVIEW,
                    billStoragePath = null,
                    billStoragePaths = emptyList(),
                    merchant = "WinMart+",
                    purchasedAt = "2026-12-02T09:30:00Z",
                    receiptSubtotalVnd = total,
                    receiptDiscountVnd = 0L,
                    receiptLineTotalVnd = total,
                    receiptTotalVnd = total,
                    ocrVersion = "debug",
                    errorMessage = null,
                    confirmedAt = null,
                    createdAt = "2026-12-02T09:30:00Z",
                    reconciliationDeltaVnd = 0L,
                    summary =
                        ScanReviewSummary(
                            totalItems = items.size,
                            pendingCount = items.count { it.reviewStatus == ScanItemReviewStatus.PENDING },
                            approvedCount = items.count { it.reviewStatus == ScanItemReviewStatus.APPROVED },
                            skippedCount = 0,
                        ),
                    items = items,
                ),
        )
    }

    private fun mockItem(
        id: String,
        lineNumber: Int,
        name: String,
        qty: Double,
        unit: String,
        priceVnd: Long,
        expiryDate: String = "2026-12-09",
        reviewStatus: ScanItemReviewStatus = ScanItemReviewStatus.APPROVED,
    ): ScanItem =
        ScanItem(
            id = id,
            lineNumber = lineNumber,
            ingredientId = "ing-$lineNumber",
            ingredientName = name,
            rawName = name,
            name = name,
            qtyDisplay = qty,
            unitDisplay = unit,
            qtyBase = qty,
            baseUnit = unit,
            conversionStatus = ScanConversionStatus.EXACT,
            expiryDate = expiryDate,
            expirySource = ScanExpirySource.ESTIMATED,
            purchasedAt = "2026-12-02T09:30:00Z",
            unitPriceVnd = priceVnd,
            priceVnd = priceVnd,
            sourceType = ScanSourceType.RECEIPT,
            matchStatus = ScanItemMatchStatus.AUTO_MATCHED,
            reviewStatus = reviewStatus,
            skipReason = null,
            auditFlags = emptyList(),
            confidenceScore = 0.95,
        )
}
