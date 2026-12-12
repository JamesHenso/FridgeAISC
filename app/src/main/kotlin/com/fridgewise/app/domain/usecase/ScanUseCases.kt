package com.fridgewise.app.domain.usecase

import com.fridgewise.app.domain.model.ConfirmScanResult
import com.fridgewise.app.domain.model.PatchField
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanFailureException
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanUploadProgress
import com.fridgewise.app.domain.repository.ScanRepository
import javax.inject.Inject

class StartScanUseCase
    @Inject
    constructor(
        private val repository: ScanRepository,
    ) {
        suspend operator fun invoke(
            fridgeId: String,
            sourceType: ScanSourceType,
            imageUris: List<String>,
            onScanCreated: (String) -> Unit = {},
            onProgress: (ScanUploadProgress) -> Unit = {},
        ): Result<ScanReview> {
            val cleanFridgeId = fridgeId.trim()
            if (cleanFridgeId.isEmpty()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Vui lòng chọn tủ lạnh trước khi quét.")),
                )
            }
            val cleanUris = imageUris.map { it.trim() }.filter { it.isNotEmpty() }
            when (sourceType) {
                ScanSourceType.RECEIPT -> {
                    if (cleanUris.isEmpty() || cleanUris.size > MAX_RECEIPT_PAGES) {
                        return Result.failure(
                            ScanFailureException(
                                ScanFailure.Validation("Hóa đơn cần từ 1 đến $MAX_RECEIPT_PAGES ảnh."),
                            ),
                        )
                    }
                }

                ScanSourceType.PRODUCT_LABEL, ScanSourceType.EXPIRY_LABEL -> {
                    if (cleanUris.size != 1) {
                        return Result.failure(
                            ScanFailureException(
                                ScanFailure.Validation("Chế độ nhãn sản phẩm chỉ nhận đúng 1 ảnh."),
                            ),
                        )
                    }
                }
            }
            return repository.startScan(
                fridgeId = cleanFridgeId,
                sourceType = sourceType,
                imageUris = cleanUris,
                onScanCreated = onScanCreated,
                onProgress = onProgress,
            )
        }

        companion object {
            const val MAX_RECEIPT_PAGES = 4
        }
    }

class RetryScanUseCase
    @Inject
    constructor(
        private val repository: ScanRepository,
    ) {
        suspend operator fun invoke(
            scanId: String,
            onProgress: (ScanUploadProgress) -> Unit = {},
        ): Result<ScanReview> {
            val cleanScanId = scanId.trim()
            if (cleanScanId.isEmpty()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Thiếu mã bản quét để thử lại.")),
                )
            }
            return repository.retryScan(cleanScanId, onProgress)
        }
    }

class GetScanReviewUseCase
    @Inject
    constructor(
        private val repository: ScanRepository,
    ) {
        suspend operator fun invoke(scanId: String): Result<ScanReview> {
            val cleanScanId = scanId.trim()
            if (cleanScanId.isEmpty()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Mã bản quét không hợp lệ.")),
                )
            }
            return repository.getScanReview(cleanScanId)
        }
    }

class UpdateScanItemUseCase
    @Inject
    constructor(
        private val repository: ScanRepository,
    ) {
        suspend operator fun invoke(
            scanId: String,
            itemId: String,
            patch: ScanItemPatch,
        ): Result<ScanItem> {
            val cleanScanId = scanId.trim()
            val cleanItemId = itemId.trim()
            if (cleanScanId.isEmpty() || cleanItemId.isEmpty()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Thiếu thông tin dòng sản phẩm.")),
                )
            }
            if (!patch.hasAnyChange()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Cần ít nhất một thay đổi để lưu.")),
                )
            }

            var normalizedPatch = patch
            if (patch.name is PatchField.Value) {
                val trimmedName = patch.name.value.trim()
                if (trimmedName.isEmpty() || trimmedName.length > MAX_ITEM_NAME_LENGTH) {
                    return Result.failure(
                        ScanFailureException(
                            ScanFailure.Validation("Tên món phải từ 1 đến $MAX_ITEM_NAME_LENGTH ký tự."),
                        ),
                    )
                }
                normalizedPatch = normalizedPatch.copy(name = PatchField.Value(trimmedName))
            }

            if (patch.qtyDisplay is PatchField.Value) {
                val qty = patch.qtyDisplay.value
                if (qty != null && (!qty.isFinite() || qty <= 0.0)) {
                    return Result.failure(
                        ScanFailureException(ScanFailure.Validation("Số lượng phải lớn hơn 0.")),
                    )
                }
            }

            if (patch.unitPriceVnd is PatchField.Value) {
                val unitPrice = patch.unitPriceVnd.value
                if (unitPrice != null && unitPrice < 0L) {
                    return Result.failure(
                        ScanFailureException(ScanFailure.Validation("Đơn giá không được âm.")),
                    )
                }
            }

            if (patch.priceVnd is PatchField.Value) {
                val price = patch.priceVnd.value
                if (price != null && price < 0L) {
                    return Result.failure(
                        ScanFailureException(ScanFailure.Validation("Thành tiền không được âm.")),
                    )
                }
            }

            return repository.updateScanItem(cleanScanId, cleanItemId, normalizedPatch)
        }

        companion object {
            const val MAX_ITEM_NAME_LENGTH = 120
        }
    }

class ConfirmScanUseCase
    @Inject
    constructor(
        private val repository: ScanRepository,
    ) {
        suspend operator fun invoke(
            scanId: String,
            idempotencyKey: String,
        ): Result<ConfirmScanResult> {
            val cleanScanId = scanId.trim()
            val cleanKey = idempotencyKey.trim()
            if (cleanScanId.isEmpty()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Thiếu mã bản quét để xác nhận.")),
                )
            }
            if (cleanKey.isEmpty() || cleanKey.length > MAX_IDEMPOTENCY_KEY_LENGTH) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Idempotency-Key không hợp lệ.")),
                )
            }
            return repository.confirmScan(cleanScanId, cleanKey)
        }

        companion object {
            const val MAX_IDEMPOTENCY_KEY_LENGTH = 128
        }
    }

class CancelScanUseCase
    @Inject
    constructor(
        private val repository: ScanRepository,
    ) {
        suspend operator fun invoke(scanId: String): Result<Unit> {
            val cleanScanId = scanId.trim()
            if (cleanScanId.isEmpty()) {
                return Result.failure(
                    ScanFailureException(ScanFailure.Validation("Thiếu mã bản quét để hủy.")),
                )
            }
            return repository.cancelScan(cleanScanId)
        }
    }
