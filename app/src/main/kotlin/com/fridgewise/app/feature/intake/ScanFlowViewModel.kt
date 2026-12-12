package com.fridgewise.app.feature.intake

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.fridgewise.app.domain.model.PatchField
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanProgressStage
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanSkipReason
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.domain.model.toScanFailure
import com.fridgewise.app.domain.usecase.CancelScanUseCase
import com.fridgewise.app.domain.usecase.ConfirmScanUseCase
import com.fridgewise.app.domain.usecase.GetScanReviewUseCase
import com.fridgewise.app.domain.usecase.RetryScanUseCase
import com.fridgewise.app.domain.usecase.StartScanUseCase
import com.fridgewise.app.domain.usecase.UpdateScanItemUseCase
import com.fridgewise.app.navigation.ScanFlowDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToLong

@HiltViewModel
class ScanFlowViewModel internal constructor(
    fridgeId: String,
    fridgeName: String,
    initialSourceType: ScanSourceType,
    private val startScan: StartScanUseCase,
    private val retryScan: RetryScanUseCase,
    private val getScanReview: GetScanReviewUseCase,
    private val updateScanItem: UpdateScanItemUseCase,
    private val confirmScan: ConfirmScanUseCase,
    private val cancelScan: CancelScanUseCase,
    private val clockMillis: () -> Long,
    private val uuidSupplier: () -> String,
) : ViewModel() {
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        startScan: StartScanUseCase,
        retryScan: RetryScanUseCase,
        getScanReview: GetScanReviewUseCase,
        updateScanItem: UpdateScanItemUseCase,
        confirmScan: ConfirmScanUseCase,
        cancelScan: CancelScanUseCase,
    ) : this(
        fridgeId = savedStateHandle.toRoute<ScanFlowDestination>().fridgeId,
        fridgeName = savedStateHandle.toRoute<ScanFlowDestination>().fridgeName,
        initialSourceType =
            parseScanSourceType(savedStateHandle.toRoute<ScanFlowDestination>().sourceType),
        startScan = startScan,
        retryScan = retryScan,
        getScanReview = getScanReview,
        updateScanItem = updateScanItem,
        confirmScan = confirmScan,
        cancelScan = cancelScan,
        clockMillis = { SystemClock.elapsedRealtime() },
        uuidSupplier = { UUID.randomUUID().toString() },
    )

    private val _uiState =
        MutableStateFlow(
            ScanFlowUiState(
                fridgeId = fridgeId,
                fridgeName = fridgeName,
                sourceType = initialSourceType,
            ),
        )
    val uiState: StateFlow<ScanFlowUiState> = _uiState.asStateFlow()

    var captureGeneration: Long = 0L
        private set

    private var processJob: Job? = null
    private var bridgeJob: Job? = null
    private var confirmJob: Job? = null

    fun switchMode(mode: ScanSourceType) {
        val current = _uiState.value
        if (current.step != ScanFlowStep.SCANNER || current.capturedUris.isNotEmpty() || current.isCapturing) {
            return
        }
        _uiState.update { it.copy(sourceType = mode, cameraError = null) }
    }

    fun setTorch(enabled: Boolean) {
        _uiState.update { it.copy(torchEnabled = enabled) }
    }

    fun reportCameraError(message: String) {
        _uiState.update { it.copy(isCapturing = false, torchEnabled = false, cameraError = message) }
    }

    fun clearCameraError() {
        _uiState.update { it.copy(cameraError = null) }
    }

    fun beginCapture(): Boolean {
        val current = _uiState.value
        if (current.isCapturing || current.step != ScanFlowStep.SCANNER) return false
        if (current.sourceType == ScanSourceType.RECEIPT && current.capturedUris.size >= MAX_RECEIPT_PAGES) {
            return false
        }
        captureGeneration++
        _uiState.update { it.copy(isCapturing = true, cameraError = null) }
        return true
    }

    fun completeCapture(
        generation: Long,
        uri: String,
    ): Boolean {
        val current = _uiState.value
        if (generation != captureGeneration || !current.isCapturing) return false
        addCapturedUris(listOf(uri))
        return true
    }

    fun failCapture(
        generation: Long,
        message: String,
    ) {
        if (generation == captureGeneration && _uiState.value.isCapturing) {
            reportCameraError(message)
        }
    }

    fun onGalleryImagesSelected(uris: List<String>) {
        if (uris.isEmpty()) return
        addCapturedUris(uris)
    }

    private fun addCapturedUris(newUris: List<String>) {
        val current = _uiState.value
        if (current.sourceType != ScanSourceType.RECEIPT) {
            val single = newUris.firstOrNull() ?: return
            _uiState.update {
                it.copy(
                    capturedUris = listOf(single),
                    isCapturing = false,
                    cameraError = null,
                    torchEnabled = false,
                )
            }
            submitCapturedPhotos()
            return
        }

        val combined = (current.capturedUris + newUris).distinct().take(MAX_RECEIPT_PAGES)
        _uiState.update {
            it.copy(
                capturedUris = combined,
                isCapturing = false,
                cameraError = null,
            )
        }
    }

    fun removeCapturedUri(uri: String) {
        _uiState.update { state ->
            state.copy(
                capturedUris = state.capturedUris.filterNot { it == uri },
                cameraError = null,
            )
        }
    }

    fun submitCapturedPhotos() {
        val current = _uiState.value
        if (current.capturedUris.isEmpty() || processJob?.isActive == true) return
        val totalPages = current.capturedUris.size
        _uiState.update {
            it.copy(
                step = ScanFlowStep.PROCESSING,
                activeScanId = null,
                progressStage = ScanProgressStage.OPTIMIZING_AND_UPLOADING,
                progressCurrentPage = 1,
                progressTotalPages = totalPages,
                processingError = null,
                review = null,
                labelForm = null,
                bridgeError = null,
                confirmIdempotencyKey = null,
                isSaved = false,
                putAwayError = null,
            )
        }
        processJob =
            viewModelScope.launch {
                val result =
                    startScan(
                        fridgeId = current.fridgeId,
                        sourceType = current.sourceType,
                        imageUris = current.capturedUris,
                        onScanCreated = { scanId ->
                            _uiState.update { it.copy(activeScanId = scanId) }
                        },
                        onProgress = { progress ->
                            _uiState.update {
                                it.copy(
                                    progressStage = progress.stage,
                                    progressCurrentPage = progress.currentPage,
                                    progressTotalPages = progress.totalPages,
                                )
                            }
                        },
                    )
                handleProcessResult(result)
            }
    }

    fun retryProcessing() {
        if (processJob?.isActive == true) return
        val current = _uiState.value
        val existingScanId = current.activeScanId
        if (existingScanId == null) {
            submitCapturedPhotos()
            return
        }

        _uiState.update {
            it.copy(
                step = ScanFlowStep.PROCESSING,
                progressStage = ScanProgressStage.READING_WITH_AI,
                progressCurrentPage = current.capturedUris.size.coerceAtLeast(1),
                progressTotalPages = current.capturedUris.size.coerceAtLeast(1),
                processingError = null,
            )
        }
        processJob =
            viewModelScope.launch {
                val result =
                    retryScan(existingScanId) { progress ->
                        _uiState.update {
                            it.copy(
                                progressStage = progress.stage,
                                progressCurrentPage = progress.currentPage,
                                progressTotalPages = progress.totalPages,
                            )
                        }
                    }
                handleProcessResult(result)
            }
    }

    private suspend fun handleProcessResult(result: Result<ScanReview>) {
        result.fold(
            onSuccess = { review -> applyLoadedReview(review) },
            onFailure = { throwable ->
                val failure = throwable.toScanFailure()
                val scanId = _uiState.value.activeScanId
                if (failure is ScanFailure.AlreadyProcessing && scanId != null) {
                    val polled = pollProcessingUntilSettled(scanId)
                    if (polled != null) {
                        handleProcessResult(polled)
                        return
                    }
                }
                if (failure is ScanFailure.AlreadyConfirmed && scanId != null) {
                    _uiState.update {
                        it.copy(
                            completedMessage = "Hóa đơn này đã được nhập vào ${_uiState.value.fridgeName}.",
                        )
                    }
                    return
                }
                _uiState.update { it.copy(processingError = failure) }
            },
        )
    }

    private suspend fun pollProcessingUntilSettled(scanId: String): Result<ScanReview>? {
        repeat(MAX_PROCESSING_POLL_ATTEMPTS) {
            delay(PROCESSING_POLL_INTERVAL_MS)
            val fetched = getScanReview(scanId)
            val review = fetched.getOrNull() ?: return fetched
            when (review.status) {
                ScanStatus.NEEDS_REVIEW, ScanStatus.CONFIRMED -> {
                    return Result.success(review)
                }

                ScanStatus.FAILED -> {
                    val failure =
                        if (review.errorMessage == "NO_ITEMS_DETECTED") {
                            ScanFailure.NoItemsDetected(
                                "Không đọc được mặt hàng nào trên ảnh. Hãy chụp rõ hơn rồi thử lại.",
                            )
                        } else {
                            ScanFailure.ProviderUnavailable("Quá trình xử lý OCR gặp sự cố. Vui lòng thử lại.")
                        }
                    return Result.failure(
                        com.fridgewise.app.domain.model
                            .ScanFailureException(failure),
                    )
                }

                ScanStatus.UPLOADED, ScanStatus.PROCESSING -> {
                    Unit
                }

                ScanStatus.CANCELLED -> {
                    return Result.failure(
                        com.fridgewise.app.domain.model.ScanFailureException(
                            ScanFailure.InvalidStatus("Bản quét đã bị hủy."),
                        ),
                    )
                }
            }
        }
        return null
    }

    private fun applyLoadedReview(review: ScanReview) {
        val labelForm =
            if (review.sourceType != ScanSourceType.RECEIPT) {
                review.items.firstOrNull()?.toLabelBridgeForm()
            } else {
                null
            }
        _uiState.update {
            it.copy(
                step = ScanFlowStep.BRIDGE_CONFIRM,
                activeScanId = review.id,
                processingError = null,
                review = review,
                labelForm = labelForm,
                bridgeError = null,
                confirmIdempotencyKey = null,
            )
        }
    }

    fun returnToScanner(cancelDraft: Boolean = false) {
        processJob?.cancel()
        bridgeJob?.cancel()
        confirmJob?.cancel()
        val draftId = _uiState.value.activeScanId
        if (cancelDraft && draftId != null && _uiState.value.review != null) {
            viewModelScope.launch { cancelScan(draftId) }
        }
        captureGeneration++
        _uiState.update { state ->
            ScanFlowUiState(
                fridgeId = state.fridgeId,
                fridgeName = state.fridgeName,
                sourceType = state.sourceType,
                step = ScanFlowStep.SCANNER,
                capturedUris =
                    if (state.sourceType == ScanSourceType.RECEIPT &&
                        !cancelDraft
                    ) {
                        state.capturedUris
                    } else {
                        emptyList()
                    },
            )
        }
    }

    fun updateLabelForm(transform: (LabelBridgeForm) -> LabelBridgeForm) {
        _uiState.update { state ->
            val current = state.labelForm ?: return@update state
            state.copy(
                labelForm = transform(current),
                bridgeError = null,
                confirmIdempotencyKey = null,
            )
        }
    }

    fun toggleReceiptItemSkip(item: ScanItem) {
        val scanId = _uiState.value.activeScanId ?: return
        if (bridgeJob?.isActive == true || _uiState.value.isSavingBridgeItem) return
        val nextStatus =
            if (item.reviewStatus == ScanItemReviewStatus.SKIPPED) {
                ScanItemReviewStatus.APPROVED
            } else {
                ScanItemReviewStatus.SKIPPED
            }
        val patch =
            if (nextStatus == ScanItemReviewStatus.SKIPPED) {
                ScanItemPatch(
                    reviewStatus = PatchField.Value(ScanItemReviewStatus.SKIPPED),
                    skipReason = PatchField.Value(ScanSkipReason.USER_SKIPPED),
                )
            } else {
                ScanItemPatch(
                    reviewStatus = PatchField.Value(ScanItemReviewStatus.APPROVED),
                    skipReason = PatchField.Value(null),
                )
            }

        bridgeJob =
            viewModelScope.launch {
                _uiState.update { it.copy(isSavingBridgeItem = true, bridgeError = null, confirmIdempotencyKey = null) }
                updateScanItem(scanId, item.id, patch).fold(
                    onSuccess = { updated -> replaceReviewItem(updated) },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isSavingBridgeItem = false,
                                bridgeError = err.toScanFailure().message,
                            )
                        }
                    },
                )
            }
    }

    fun openReceiptItemEditor(itemId: String?) {
        _uiState.update { it.copy(editingReceiptItemId = itemId, bridgeError = null) }
    }

    fun stepReceiptItemQty(
        item: ScanItem,
        deltaSteps: Int,
    ) {
        val scanId = _uiState.value.activeScanId ?: return
        if (bridgeJob?.isActive == true || _uiState.value.isSavingBridgeItem) return

        val (step, minQty) =
            when (item.unitDisplay?.trim()?.lowercase(Locale.ROOT)) {
                "g", "ml" -> 100.0 to 50.0
                "kg", "lít", "lit", "l" -> 0.5 to 0.5
                else -> 1.0 to 1.0
            }
        val currentQty = item.qtyDisplay ?: minQty
        val nextQty = (currentQty + deltaSteps * step).coerceAtLeast(minQty)
        if (nextQty == currentQty) return

        val nextPrice =
            if (item.priceVnd != null && currentQty > 0.0) {
                ((item.priceVnd.toDouble() / currentQty) * nextQty).roundToLong()
            } else {
                null
            }

        val patch =
            ScanItemPatch(
                qtyDisplay = PatchField.Value(nextQty),
                priceVnd = nextPrice?.let { PatchField.Value(it) } ?: PatchField.Unchanged,
                reviewStatus = PatchField.Value(ScanItemReviewStatus.APPROVED),
                skipReason = PatchField.Value(null),
            )

        bridgeJob =
            viewModelScope.launch {
                _uiState.update { it.copy(isSavingBridgeItem = true, bridgeError = null, confirmIdempotencyKey = null) }
                updateScanItem(scanId, item.id, patch).fold(
                    onSuccess = { updated -> replaceReviewItem(updated) },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isSavingBridgeItem = false,
                                bridgeError = err.toScanFailure().message,
                            )
                        }
                    },
                )
            }
    }

    fun saveReceiptItemEdit(
        item: ScanItem,
        name: String,
        qtyText: String,
        unit: String,
        priceText: String,
        expiryDate: String? = item.expiryDate,
    ) {
        val scanId = _uiState.value.activeScanId ?: return
        val trimmedName = name.trim()
        val parsedQty = qtyText.trim().replace(',', '.').toDoubleOrNull()
        val cleanUnit = unit.trim()
        val parsedPrice = priceText.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
        val cleanExpiry = expiryDate?.trim()?.takeIf { it.isNotEmpty() }
        val expirySource =
            when {
                cleanExpiry == null -> ScanExpirySource.NONE
                cleanExpiry == item.expiryDate -> item.expirySource
                else -> ScanExpirySource.USER_INPUT
            }
        if (trimmedName.isEmpty() || parsedQty == null || parsedQty <= 0.0 || cleanUnit.isEmpty()) {
            _uiState.update {
                it.copy(bridgeError = "Vui lòng nhập tên món, số lượng > 0 và đơn vị hợp lệ.")
            }
            return
        }
        val patch =
            ScanItemPatch(
                name = PatchField.Value(trimmedName),
                qtyDisplay = PatchField.Value(parsedQty),
                unitDisplay = PatchField.Value(cleanUnit),
                expiryDate = PatchField.Value(cleanExpiry),
                expirySource = PatchField.Value(expirySource),
                priceVnd = if (parsedPrice != null) PatchField.Value(parsedPrice) else PatchField.Unchanged,
                reviewStatus = PatchField.Value(ScanItemReviewStatus.APPROVED),
                skipReason = PatchField.Value(null),
            )
        bridgeJob =
            viewModelScope.launch {
                _uiState.update { it.copy(isSavingBridgeItem = true, bridgeError = null, confirmIdempotencyKey = null) }
                updateScanItem(scanId, item.id, patch).fold(
                    onSuccess = { updated ->
                        replaceReviewItem(updated)
                        _uiState.update { it.copy(editingReceiptItemId = null) }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isSavingBridgeItem = false,
                                bridgeError = err.toScanFailure().message,
                            )
                        }
                    },
                )
            }
    }

    private fun replaceReviewItem(
        updated: ScanItem,
        keepSaving: Boolean = false,
    ) {
        _uiState.update { state ->
            val review = state.review ?: return@update state.copy(isSavingBridgeItem = keepSaving)
            val nextItems = review.items.map { if (it.id == updated.id) updated else it }
            val receiptLineTotalVnd =
                nextItems
                    .filter { it.reviewStatus != ScanItemReviewStatus.SKIPPED }
                    .sumOf { it.priceVnd ?: 0L }
            val reconciliationDeltaVnd =
                review.receiptTotalVnd?.let { receiptLineTotalVnd - it }
            state.copy(
                isSavingBridgeItem = keepSaving,
                review =
                    review.copy(
                        items = nextItems,
                        receiptLineTotalVnd = receiptLineTotalVnd,
                        reconciliationDeltaVnd = reconciliationDeltaVnd,
                        summary =
                            review.summary.copy(
                                totalItems = nextItems.size,
                                pendingCount = nextItems.count { it.reviewStatus == ScanItemReviewStatus.PENDING },
                                approvedCount = nextItems.count { it.reviewStatus == ScanItemReviewStatus.APPROVED },
                                skippedCount = nextItems.count { it.reviewStatus == ScanItemReviewStatus.SKIPPED },
                            ),
                    ),
            )
        }
    }

    fun confirmBridgeAndPutAway() {
        if (confirmJob?.isActive == true || bridgeJob?.isActive == true) return
        val state = _uiState.value
        val review = state.review ?: return
        val scanId = review.id

        if (state.sourceType != ScanSourceType.RECEIPT && state.labelForm != null) {
            val form = state.labelForm
            val trimmedName = form.name.trim()
            val parsedQty =
                form.qtyText
                    .trim()
                    .replace(',', '.')
                    .toDoubleOrNull()
            val cleanUnit = form.unit.trim()
            val parsedPrice =
                form.priceText
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.toLongOrNull()
            if (trimmedName.isEmpty()) {
                _uiState.update { it.copy(bridgeError = "Tên món không được để trống.") }
                return
            }
            if (parsedQty == null || parsedQty <= 0.0 || cleanUnit.isEmpty()) {
                _uiState.update { it.copy(bridgeError = "Mỗi món được chọn cần có số lượng > 0 và đơn vị hợp lệ.") }
                return
            }
            if (parsedPrice != null && parsedPrice < 0L) {
                _uiState.update { it.copy(bridgeError = "Thành tiền không được âm.") }
                return
            }

            bridgeJob =
                viewModelScope.launch {
                    _uiState.update { it.copy(isSavingBridgeItem = true, bridgeError = null) }
                    val original = review.items.firstOrNull { it.id == form.itemId }
                    val expirySource =
                        when {
                            form.expiryDate.isNullOrBlank() -> ScanExpirySource.NONE
                            original != null && original.expiryDate == form.expiryDate -> original.expirySource
                            else -> ScanExpirySource.USER_INPUT
                        }
                    val patch =
                        ScanItemPatch(
                            name = PatchField.Value(trimmedName),
                            qtyDisplay = PatchField.Value(parsedQty),
                            unitDisplay = PatchField.Value(cleanUnit),
                            expiryDate = PatchField.Value(form.expiryDate?.takeIf { it.isNotBlank() }),
                            expirySource = PatchField.Value(expirySource),
                            priceVnd = PatchField.Value(parsedPrice),
                            reviewStatus = PatchField.Value(ScanItemReviewStatus.APPROVED),
                            skipReason = PatchField.Value(null),
                        )
                    updateScanItem(scanId, form.itemId, patch).fold(
                        onSuccess = { updated ->
                            replaceReviewItem(updated)
                            launchConfirmPutAway()
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(isSavingBridgeItem = false, bridgeError = err.toScanFailure().message)
                            }
                        },
                    )
                }
            return
        }

        val activeItems = review.items.filter { it.reviewStatus != ScanItemReviewStatus.SKIPPED }
        if (activeItems.isEmpty()) {
            _uiState.update { it.copy(bridgeError = "Hãy giữ ít nhất 1 thực phẩm để đưa vào tủ lạnh.") }
            return
        }
        val invalidPending =
            activeItems.firstOrNull {
                it.qtyDisplay == null || it.qtyDisplay <= 0.0 || it.unitDisplay.isNullOrBlank()
            }
        if (invalidPending != null) {
            _uiState.update {
                it.copy(
                    bridgeError =
                        "Món \"${invalidPending.name}\" thiếu số lượng hoặc đơn vị. " +
                            "Chạm để sửa nhanh trước khi xác nhận.",
                    editingReceiptItemId = invalidPending.id,
                )
            }
            return
        }

        val pendingToApprove = activeItems.filter { it.reviewStatus == ScanItemReviewStatus.PENDING }
        if (pendingToApprove.isNotEmpty()) {
            bridgeJob =
                viewModelScope.launch {
                    _uiState.update { it.copy(isSavingBridgeItem = true, bridgeError = null) }
                    for (item in pendingToApprove) {
                        val result =
                            updateScanItem(
                                scanId,
                                item.id,
                                ScanItemPatch(
                                    reviewStatus = PatchField.Value(ScanItemReviewStatus.APPROVED),
                                    skipReason = PatchField.Value(null),
                                ),
                            )
                        val updated =
                            result.getOrElse { err ->
                                _uiState.update {
                                    it.copy(isSavingBridgeItem = false, bridgeError = err.toScanFailure().message)
                                }
                                return@launch
                            }
                        replaceReviewItem(updated)
                    }
                    launchConfirmPutAway()
                }
            return
        }

        launchConfirmPutAway()
    }

    fun retryPutAway() {
        if (confirmJob?.isActive == true) return
        launchConfirmPutAway()
    }

    fun backFromPutAwayError() {
        confirmJob?.cancel()
        _uiState.update {
            it.copy(
                step = ScanFlowStep.BRIDGE_CONFIRM,
                isConfirming = false,
                putAwayError = null,
            )
        }
    }

    private fun launchConfirmPutAway() {
        val current = _uiState.value
        val scanId = current.activeScanId ?: return
        val idempotencyKey = current.confirmIdempotencyKey ?: uuidSupplier()
        _uiState.update {
            it.copy(
                step = ScanFlowStep.PUT_AWAY,
                confirmIdempotencyKey = idempotencyKey,
                isConfirming = true,
                isSaved = false,
                putAwayError = null,
            )
        }

        confirmJob =
            viewModelScope.launch {
                val startedAt = clockMillis()
                try {
                    val result = confirmScan(scanId = scanId, idempotencyKey = idempotencyKey)
                    result.fold(
                        onSuccess = { confirmed ->
                            val elapsed = clockMillis() - startedAt
                            val remaining = PUT_AWAY_MIN_MILLIS - elapsed
                            if (remaining > 0L) {
                                delay(remaining)
                            }
                            val count = confirmed.createdCount.coerceAtLeast(1)
                            _uiState.update {
                                it.copy(
                                    isConfirming = false,
                                    isSaved = true,
                                    savedCount = count,
                                )
                            }
                            delay(PUT_AWAY_SUCCESS_MILLIS)
                            _uiState.update {
                                it.copy(
                                    completedMessage = "Đã thêm $count món vào ${it.fridgeName}",
                                )
                            }
                        },
                        onFailure = { throwable ->
                            val failure = throwable.toScanFailure()
                            if (failure is ScanFailure.AlreadyConfirmed) {
                                val fallbackCount =
                                    _uiState.value.review
                                        ?.items
                                        ?.count {
                                            it.reviewStatus == ScanItemReviewStatus.APPROVED
                                        }?.coerceAtLeast(1) ?: 1
                                _uiState.update {
                                    it.copy(
                                        isConfirming = false,
                                        isSaved = true,
                                        savedCount = fallbackCount,
                                    )
                                }
                                delay(PUT_AWAY_SUCCESS_MILLIS)
                                _uiState.update {
                                    it.copy(
                                        completedMessage = "Đã thêm $fallbackCount món vào ${it.fridgeName}",
                                    )
                                }
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isConfirming = false,
                                        isSaved = false,
                                        putAwayError = failure.message,
                                    )
                                }
                            }
                        },
                    )
                } catch (e: CancellationException) {
                    throw e
                }
            }
    }

    private fun ScanItem.toLabelBridgeForm(): LabelBridgeForm =
        LabelBridgeForm(
            itemId = id,
            name = name,
            qtyText = formatQuantityForInput(qtyDisplay),
            unit = unitDisplay ?: "g",
            expiryDate = expiryDate,
            priceText = priceVnd?.toString().orEmpty(),
            imageUrl = imageUrl,
            imageAsset = imageAsset,
        )

    private fun formatQuantityForInput(value: Double?): String {
        if (value == null) return ""
        val asLong = value.toLong()
        return if (value == asLong.toDouble()) {
            asLong.toString()
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }
    }

    companion object {
        const val MAX_RECEIPT_PAGES = 4
        const val PUT_AWAY_MIN_MILLIS = 1_400L
        const val PUT_AWAY_SUCCESS_MILLIS = 1_100L
        private const val PROCESSING_POLL_INTERVAL_MS = 1_500L
        private const val MAX_PROCESSING_POLL_ATTEMPTS = 40

        private fun parseScanSourceType(raw: String): ScanSourceType =
            ScanSourceType.entries.firstOrNull { it.name == raw } ?: ScanSourceType.RECEIPT
    }
}
