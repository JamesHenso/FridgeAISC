package com.fridgewise.app.feature.intake

import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanProgressStage
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanSourceType

enum class ScanFlowStep {
    SCANNER,
    PROCESSING,
    BRIDGE_CONFIRM,
    PUT_AWAY,
}

data class LabelBridgeForm(
    val itemId: String,
    val name: String,
    val qtyText: String,
    val unit: String,
    val expiryDate: String?,
    val priceText: String,
    val imageUrl: String? = null,
    val imageAsset: String? = null,
)

data class ScanFlowUiState(
    val fridgeId: String,
    val fridgeName: String,
    val sourceType: ScanSourceType,
    val step: ScanFlowStep = ScanFlowStep.SCANNER,
    val capturedUris: List<String> = emptyList(),
    val torchEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val cameraError: String? = null,
    val activeScanId: String? = null,
    val progressStage: ScanProgressStage = ScanProgressStage.OPTIMIZING_AND_UPLOADING,
    val progressCurrentPage: Int = 1,
    val progressTotalPages: Int = 1,
    val processingError: ScanFailure? = null,
    val review: ScanReview? = null,
    val labelForm: LabelBridgeForm? = null,
    val bridgeError: String? = null,
    val isSavingBridgeItem: Boolean = false,
    val editingReceiptItemId: String? = null,
    val confirmIdempotencyKey: String? = null,
    val isConfirming: Boolean = false,
    val isSaved: Boolean = false,
    val savedCount: Int = 0,
    val putAwayError: String? = null,
    val completedMessage: String? = null,
)
