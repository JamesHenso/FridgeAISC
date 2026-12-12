package com.fridgewise.app.feature.intake

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ScanFlowRoute(
    onClose: () -> Unit,
    onCompleted: (message: String) -> Unit,
    viewModel: ScanFlowViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.completedMessage) {
        val message = state.completedMessage
        if (!message.isNullOrBlank()) {
            onCompleted(message)
        }
    }

    AnimatedContent(
        targetState = state.step,
        transitionSpec = {
            (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 16 }) togetherWith
                fadeOut(tween(180))
        },
        label = "ScanFlowStepTransition",
    ) { step ->
        when (step) {
            ScanFlowStep.SCANNER -> {
                ScannerHostScreen(
                    state = state,
                    onClose = {
                        viewModel.returnToScanner(cancelDraft = false)
                        onClose()
                    },
                    onSwitchMode = viewModel::switchMode,
                    onToggleTorch = { viewModel.setTorch(!state.torchEnabled) },
                    onBeginCapture = viewModel::beginCapture,
                    onCaptureComplete = { generation, uri ->
                        viewModel.completeCapture(generation, uri)
                    },
                    onCaptureFail = viewModel::failCapture,
                    onReportCameraError = viewModel::reportCameraError,
                    onGallerySelected = viewModel::onGalleryImagesSelected,
                    onRemovePage = viewModel::removeCapturedUri,
                    onContinueReceipt = viewModel::submitCapturedPhotos,
                    captureGenerationProvider = { viewModel.captureGeneration },
                )
            }

            ScanFlowStep.PROCESSING -> {
                ScanProcessingScreen(
                    state = state,
                    onBackToScanner = { viewModel.returnToScanner(cancelDraft = false) },
                    onRetryProcess = viewModel::retryProcessing,
                )
            }

            ScanFlowStep.BRIDGE_CONFIRM -> {
                ScanBridgeConfirmScreen(
                    state = state,
                    onBack = { viewModel.returnToScanner(cancelDraft = true) },
                    onUpdateLabelForm = viewModel::updateLabelForm,
                    onToggleReceiptItemSkip = viewModel::toggleReceiptItemSkip,
                    onStepReceiptItemQty = viewModel::stepReceiptItemQty,
                    onOpenReceiptItemEditor = viewModel::openReceiptItemEditor,
                    onSaveReceiptItemEdit = viewModel::saveReceiptItemEdit,
                    onConfirm = viewModel::confirmBridgeAndPutAway,
                )
            }

            ScanFlowStep.PUT_AWAY -> {
                PutAwayAnimationScreen(
                    fridgeName = state.fridgeName,
                    items = state.review?.items.orEmpty(),
                    saved = state.isSaved,
                    savedCount = state.savedCount,
                    error = state.putAwayError,
                    onRetry = viewModel::retryPutAway,
                    onBack = viewModel::backFromPutAwayError,
                )
            }
        }
    }
}
