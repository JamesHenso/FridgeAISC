package com.fridgewise.app.data.remote.dto

import com.fridgewise.app.domain.model.ConfirmScanResult
import com.fridgewise.app.domain.model.PatchField
import com.fridgewise.app.domain.model.ScanAuditFlag
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanReviewSummary
import com.fridgewise.app.domain.model.ScanSkipReason
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.feature.ingredient.catalogImageUrl
import com.fridgewise.app.feature.ingredient.legacyIngredientAsset
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.util.Locale

@Serializable
data class CreateScanRequestDto(
    val id: String,
    @SerialName("source_type")
    val sourceType: String,
    @SerialName("bill_storage_paths")
    val billStoragePaths: List<String>,
    @SerialName("bill_storage_path")
    val billStoragePath: String? = null,
)

@Serializable
data class ScanRecordDto(
    val id: String,
    @SerialName("fridge_id")
    val fridgeId: String,
    @SerialName("source_type")
    val sourceType: String,
    val status: String,
    @SerialName("bill_storage_path")
    val billStoragePath: String? = null,
    @SerialName("bill_storage_paths")
    val billStoragePaths: List<String> = emptyList(),
    val merchant: String? = null,
    @SerialName("purchased_at")
    val purchasedAt: String? = null,
    @SerialName("receipt_subtotal_vnd")
    val receiptSubtotalVnd: Long? = null,
    @SerialName("receipt_discount_vnd")
    val receiptDiscountVnd: Long? = null,
    @SerialName("receipt_line_total_vnd")
    val receiptLineTotalVnd: Long? = null,
    @SerialName("receipt_total_vnd")
    val receiptTotalVnd: Long? = null,
    @SerialName("ocr_version")
    val ocrVersion: String? = null,
    @SerialName("error_message")
    val errorMessage: String? = null,
    @SerialName("confirmed_at")
    val confirmedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String = "",
)

@Serializable
data class ScanReviewSummaryDto(
    @SerialName("total_items")
    val totalItems: Int = 0,
    @SerialName("pending_count")
    val pendingCount: Int = 0,
    @SerialName("approved_count")
    val approvedCount: Int = 0,
    @SerialName("skipped_count")
    val skippedCount: Int = 0,
)

@Serializable
data class ScanItemDto(
    val id: String,
    @SerialName("line_number")
    val lineNumber: Int,
    @SerialName("ingredient_id")
    val ingredientId: String? = null,
    @SerialName("ingredient_name")
    val ingredientName: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
    @SerialName("raw_name")
    val rawName: String,
    val name: String,
    @SerialName("qty_display")
    val qtyDisplay: Double? = null,
    @SerialName("unit_display")
    val unitDisplay: String? = null,
    @SerialName("qty_base")
    val qtyBase: Double? = null,
    @SerialName("base_unit")
    val baseUnit: String? = null,
    @SerialName("conversion_status")
    val conversionStatus: String = "UNKNOWN",
    @SerialName("expiry_date")
    val expiryDate: String? = null,
    @SerialName("expiry_source")
    val expirySource: String = "NONE",
    @SerialName("purchased_at")
    val purchasedAt: String? = null,
    @SerialName("unit_price_vnd")
    val unitPriceVnd: Long? = null,
    @SerialName("price_vnd")
    val priceVnd: Long? = null,
    @SerialName("source_type")
    val sourceType: String = "RECEIPT",
    @SerialName("match_status")
    val matchStatus: String = "UNMATCHED",
    @SerialName("review_status")
    val reviewStatus: String = "PENDING",
    @SerialName("skip_reason")
    val skipReason: String? = null,
    @SerialName("audit_flags")
    val auditFlags: List<String> = emptyList(),
    @SerialName("confidence_score")
    val confidenceScore: Double? = null,
)

@Serializable
data class ScanReviewDto(
    val id: String,
    @SerialName("fridge_id")
    val fridgeId: String,
    @SerialName("source_type")
    val sourceType: String,
    val status: String,
    @SerialName("bill_storage_path")
    val billStoragePath: String? = null,
    @SerialName("bill_storage_paths")
    val billStoragePaths: List<String> = emptyList(),
    val merchant: String? = null,
    @SerialName("purchased_at")
    val purchasedAt: String? = null,
    @SerialName("receipt_subtotal_vnd")
    val receiptSubtotalVnd: Long? = null,
    @SerialName("receipt_discount_vnd")
    val receiptDiscountVnd: Long? = null,
    @SerialName("receipt_line_total_vnd")
    val receiptLineTotalVnd: Long? = null,
    @SerialName("receipt_total_vnd")
    val receiptTotalVnd: Long? = null,
    @SerialName("ocr_version")
    val ocrVersion: String? = null,
    @SerialName("error_message")
    val errorMessage: String? = null,
    @SerialName("confirmed_at")
    val confirmedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String = "",
    @SerialName("reconciliation_delta_vnd")
    val reconciliationDeltaVnd: Long? = null,
    val summary: ScanReviewSummaryDto = ScanReviewSummaryDto(),
    val items: List<ScanItemDto> = emptyList(),
)

@Serializable
data class ConfirmScanResultDto(
    @SerialName("scan_id")
    val scanId: String,
    val status: String,
    @SerialName("created_count")
    val createdCount: Int = 0,
    @SerialName("created_food_ids")
    val createdFoodIds: List<String> = emptyList(),
)

fun ScanReviewSummaryDto.toDomain(): ScanReviewSummary =
    ScanReviewSummary(
        totalItems = totalItems,
        pendingCount = pendingCount,
        approvedCount = approvedCount,
        skippedCount = skippedCount,
    )

fun ScanItemDto.toDomain(): ScanItem =
    ScanItem(
        id = id,
        lineNumber = lineNumber,
        ingredientId = ingredientId,
        ingredientName = ingredientName,
        rawName = rawName,
        name = name,
        qtyDisplay = qtyDisplay,
        unitDisplay = unitDisplay,
        qtyBase = qtyBase,
        baseUnit = baseUnit,
        conversionStatus = parseConversionStatus(conversionStatus),
        expiryDate = expiryDate,
        expirySource = parseExpirySource(expirySource),
        purchasedAt = purchasedAt,
        unitPriceVnd = unitPriceVnd,
        priceVnd = priceVnd,
        sourceType = parseSourceType(sourceType),
        matchStatus = parseMatchStatus(matchStatus),
        reviewStatus = parseReviewStatus(reviewStatus),
        skipReason = skipReason?.let(::parseSkipReason),
        auditFlags = auditFlags.mapNotNull(::parseAuditFlag),
        confidenceScore = confidenceScore,
        imageUrl = catalogImageUrl(imageUrl),
        imageAsset = legacyIngredientAsset(imageUrl),
    )

fun ScanReviewDto.toDomain(): ScanReview =
    ScanReview(
        id = id,
        fridgeId = fridgeId,
        sourceType = parseSourceType(sourceType),
        status = parseScanStatus(status),
        billStoragePath = billStoragePath,
        billStoragePaths = billStoragePaths,
        merchant = merchant,
        purchasedAt = purchasedAt,
        receiptSubtotalVnd = receiptSubtotalVnd,
        receiptDiscountVnd = receiptDiscountVnd,
        receiptLineTotalVnd = receiptLineTotalVnd,
        receiptTotalVnd = receiptTotalVnd,
        ocrVersion = ocrVersion,
        errorMessage = errorMessage,
        confirmedAt = confirmedAt,
        createdAt = createdAt,
        reconciliationDeltaVnd = reconciliationDeltaVnd,
        summary = summary.toDomain(),
        items = items.map { it.toDomain() },
    )

fun ConfirmScanResultDto.toDomain(): ConfirmScanResult =
    ConfirmScanResult(
        scanId = scanId,
        status = parseScanStatus(status),
        createdCount = createdCount,
        createdFoodIds = createdFoodIds,
    )

/**
 * Serializes only explicitly modified fields to JSON so `PatchField.Unchanged` is omitted
 * and `PatchField.Value(null)` explicitly clears nullable columns even when `explicitNulls = true`.
 */
fun ScanItemPatch.toJsonObject(): JsonObject =
    buildJsonObject {
        when (ingredientId) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("ingredient_id", ingredientId.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (name) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("name", JsonPrimitive(name.value))
        }
        when (qtyDisplay) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("qty_display", qtyDisplay.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (unitDisplay) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("unit_display", unitDisplay.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (expiryDate) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("expiry_date", expiryDate.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (expirySource) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("expiry_source", JsonPrimitive(expirySource.value.name))
        }
        when (purchasedAt) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("purchased_at", purchasedAt.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (unitPriceVnd) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("unit_price_vnd", unitPriceVnd.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (priceVnd) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("price_vnd", priceVnd.value?.let(::JsonPrimitive) ?: JsonNull)
        }
        when (reviewStatus) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("review_status", JsonPrimitive(reviewStatus.value.name))
        }
        when (skipReason) {
            PatchField.Unchanged -> Unit
            is PatchField.Value -> put("skip_reason", skipReason.value?.let { JsonPrimitive(it.name) } ?: JsonNull)
        }
    }

private fun parseSourceType(raw: String): ScanSourceType =
    when (raw.uppercase(Locale.ROOT)) {
        "PRODUCT_LABEL" -> ScanSourceType.PRODUCT_LABEL
        "EXPIRY_LABEL" -> ScanSourceType.EXPIRY_LABEL
        else -> ScanSourceType.RECEIPT
    }

private fun parseScanStatus(raw: String): ScanStatus =
    when (raw.uppercase(Locale.ROOT)) {
        "UPLOADED" -> ScanStatus.UPLOADED
        "PROCESSING" -> ScanStatus.PROCESSING
        "NEEDS_REVIEW" -> ScanStatus.NEEDS_REVIEW
        "CONFIRMED" -> ScanStatus.CONFIRMED
        "FAILED" -> ScanStatus.FAILED
        else -> ScanStatus.CANCELLED
    }

private fun parseExpirySource(raw: String): ScanExpirySource =
    when (raw.uppercase(Locale.ROOT)) {
        "LABEL" -> ScanExpirySource.LABEL
        "USER_INPUT" -> ScanExpirySource.USER_INPUT
        "ESTIMATED" -> ScanExpirySource.ESTIMATED
        else -> ScanExpirySource.NONE
    }

private fun parseConversionStatus(raw: String): ScanConversionStatus =
    when (raw.uppercase(Locale.ROOT)) {
        "EXACT" -> ScanConversionStatus.EXACT
        "ESTIMATED" -> ScanConversionStatus.ESTIMATED
        else -> ScanConversionStatus.UNKNOWN
    }

private fun parseMatchStatus(raw: String): ScanItemMatchStatus =
    when (raw.uppercase(Locale.ROOT)) {
        "AUTO_MATCHED" -> ScanItemMatchStatus.AUTO_MATCHED
        "USER_MATCHED" -> ScanItemMatchStatus.USER_MATCHED
        else -> ScanItemMatchStatus.UNMATCHED
    }

private fun parseReviewStatus(raw: String): ScanItemReviewStatus =
    when (raw.uppercase(Locale.ROOT)) {
        "APPROVED" -> ScanItemReviewStatus.APPROVED
        "SKIPPED" -> ScanItemReviewStatus.SKIPPED
        else -> ScanItemReviewStatus.PENDING
    }

private fun parseSkipReason(raw: String): ScanSkipReason? =
    when (raw.uppercase(Locale.ROOT)) {
        "NON_FOOD" -> ScanSkipReason.NON_FOOD
        "BAG_OR_FEE" -> ScanSkipReason.BAG_OR_FEE
        "DISCOUNT_LINE" -> ScanSkipReason.DISCOUNT_LINE
        "USER_SKIPPED" -> ScanSkipReason.USER_SKIPPED
        else -> null
    }

private fun parseAuditFlag(raw: String): ScanAuditFlag? =
    when (raw.uppercase(Locale.ROOT)) {
        "MATH_MISMATCH" -> ScanAuditFlag.MATH_MISMATCH
        "MISSING_QTY" -> ScanAuditFlag.MISSING_QTY
        "MISSING_UNIT" -> ScanAuditFlag.MISSING_UNIT
        "DECIMAL_SHIFT_SUSPECT" -> ScanAuditFlag.DECIMAL_SHIFT_SUSPECT
        "DECIMAL_SHIFT_CORRECTED" -> ScanAuditFlag.DECIMAL_SHIFT_CORRECTED
        "OVERLAP_SUSPECT" -> ScanAuditFlag.OVERLAP_SUSPECT
        "RECEIPT_TOTAL_MISMATCH" -> ScanAuditFlag.RECEIPT_TOTAL_MISMATCH
        "UNMATCHED_INGREDIENT" -> ScanAuditFlag.UNMATCHED_INGREDIENT
        else -> null
    }
