package com.fridgewise.app.domain.model

enum class ScanSourceType {
    RECEIPT,
    PRODUCT_LABEL,
    EXPIRY_LABEL,
}

enum class ScanStatus {
    UPLOADED,
    PROCESSING,
    NEEDS_REVIEW,
    CONFIRMED,
    FAILED,
    CANCELLED,
}

enum class ScanExpirySource {
    LABEL,
    USER_INPUT,
    ESTIMATED,
    NONE,
}

enum class ScanConversionStatus {
    EXACT,
    ESTIMATED,
    UNKNOWN,
}

enum class ScanItemMatchStatus {
    AUTO_MATCHED,
    USER_MATCHED,
    UNMATCHED,
}

enum class ScanItemReviewStatus {
    PENDING,
    APPROVED,
    SKIPPED,
}

enum class ScanAuditFlag {
    MATH_MISMATCH,
    MISSING_QTY,
    MISSING_UNIT,
    DECIMAL_SHIFT_SUSPECT,
    DECIMAL_SHIFT_CORRECTED,
    OVERLAP_SUSPECT,
    RECEIPT_TOTAL_MISMATCH,
    UNMATCHED_INGREDIENT,
}

enum class ScanSkipReason {
    NON_FOOD,
    BAG_OR_FEE,
    DISCOUNT_LINE,
    USER_SKIPPED,
}

enum class ScanProgressStage {
    OPTIMIZING_AND_UPLOADING,
    READING_WITH_AI,
    AUDITING_AND_MATCHING,
}

data class ScanReviewSummary(
    val totalItems: Int,
    val pendingCount: Int,
    val approvedCount: Int,
    val skippedCount: Int,
)

data class ScanItem(
    val id: String,
    val lineNumber: Int,
    val ingredientId: String?,
    val ingredientName: String?,
    val rawName: String,
    val name: String,
    val qtyDisplay: Double?,
    val unitDisplay: String?,
    val qtyBase: Double?,
    val baseUnit: String?,
    val conversionStatus: ScanConversionStatus,
    val expiryDate: String?,
    val expirySource: ScanExpirySource,
    val purchasedAt: String?,
    val unitPriceVnd: Long?,
    val priceVnd: Long?,
    val sourceType: ScanSourceType,
    val matchStatus: ScanItemMatchStatus,
    val reviewStatus: ScanItemReviewStatus,
    val skipReason: ScanSkipReason?,
    val auditFlags: List<ScanAuditFlag>,
    val confidenceScore: Double?,
    val imageUrl: String? = null,
    val imageAsset: String? = null,
)

data class ScanReview(
    val id: String,
    val fridgeId: String,
    val sourceType: ScanSourceType,
    val status: ScanStatus,
    val billStoragePath: String?,
    val billStoragePaths: List<String>,
    val merchant: String?,
    val purchasedAt: String?,
    val receiptSubtotalVnd: Long?,
    val receiptDiscountVnd: Long?,
    val receiptLineTotalVnd: Long?,
    val receiptTotalVnd: Long?,
    val ocrVersion: String?,
    val errorMessage: String?,
    val confirmedAt: String?,
    val createdAt: String,
    val reconciliationDeltaVnd: Long?,
    val summary: ScanReviewSummary,
    val items: List<ScanItem>,
)

data class ConfirmScanResult(
    val scanId: String,
    val status: ScanStatus,
    val createdCount: Int,
    val createdFoodIds: List<String>,
)

data class ScanUploadProgress(
    val stage: ScanProgressStage,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
)

data class ProcessedImagePayload(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val fileExtension: String = "jpg",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProcessedImagePayload) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            fileExtension == other.fileExtension
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileExtension.hashCode()
        return result
    }
}

sealed interface PatchField<out T> {
    data object Unchanged : PatchField<Nothing>

    data class Value<T>(
        val value: T,
    ) : PatchField<T>
}

data class ScanItemPatch(
    val ingredientId: PatchField<String?> = PatchField.Unchanged,
    val name: PatchField<String> = PatchField.Unchanged,
    val qtyDisplay: PatchField<Double?> = PatchField.Unchanged,
    val unitDisplay: PatchField<String?> = PatchField.Unchanged,
    val expiryDate: PatchField<String?> = PatchField.Unchanged,
    val expirySource: PatchField<ScanExpirySource> = PatchField.Unchanged,
    val purchasedAt: PatchField<String?> = PatchField.Unchanged,
    val unitPriceVnd: PatchField<Long?> = PatchField.Unchanged,
    val priceVnd: PatchField<Long?> = PatchField.Unchanged,
    val reviewStatus: PatchField<ScanItemReviewStatus> = PatchField.Unchanged,
    val skipReason: PatchField<ScanSkipReason?> = PatchField.Unchanged,
) {
    fun hasAnyChange(): Boolean =
        ingredientId !is PatchField.Unchanged ||
            name !is PatchField.Unchanged ||
            qtyDisplay !is PatchField.Unchanged ||
            unitDisplay !is PatchField.Unchanged ||
            expiryDate !is PatchField.Unchanged ||
            expirySource !is PatchField.Unchanged ||
            purchasedAt !is PatchField.Unchanged ||
            unitPriceVnd !is PatchField.Unchanged ||
            priceVnd !is PatchField.Unchanged ||
            reviewStatus !is PatchField.Unchanged ||
            skipReason !is PatchField.Unchanged
}

sealed interface ScanFailure {
    val message: String

    data class Validation(
        override val message: String,
    ) : ScanFailure

    data class Unauthorized(
        override val message: String,
    ) : ScanFailure

    data class Forbidden(
        override val message: String,
    ) : ScanFailure

    data class NotFound(
        override val message: String,
    ) : ScanFailure

    data class AlreadyProcessing(
        override val message: String,
    ) : ScanFailure

    data class AlreadyConfirmed(
        override val message: String,
    ) : ScanFailure

    data class InvalidStatus(
        override val message: String,
    ) : ScanFailure

    data class QuotaExceeded(
        override val message: String,
    ) : ScanFailure

    data class NoItemsDetected(
        override val message: String,
    ) : ScanFailure

    data class ProviderUnavailable(
        override val message: String,
        val isTimeout: Boolean = false,
    ) : ScanFailure

    data class StorageUploadFailed(
        override val message: String,
    ) : ScanFailure

    data class Network(
        override val message: String,
    ) : ScanFailure

    data class Unknown(
        override val message: String,
    ) : ScanFailure
}

class ScanFailureException(
    val failure: ScanFailure,
    cause: Throwable? = null,
) : Exception(failure.message, cause)

fun Throwable.toScanFailure(): ScanFailure =
    when (this) {
        is ScanFailureException -> failure
        else -> ScanFailure.Unknown(message?.takeIf { it.isNotBlank() } ?: "Đã xảy ra lỗi không mong muốn.")
    }
