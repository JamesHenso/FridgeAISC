package com.fridgewise.app.feature.intake

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanProgressStage
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.ui.components.FridgeWiseCard
import com.fridgewise.app.ui.components.fridgeWiseCardColors
import com.fridgewise.app.ui.theme.FridgeWiseTheme

@Composable
fun ScanProcessingScreen(
    state: ScanFlowUiState,
    onBackToScanner: () -> Unit,
    onRetryProcess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ChompSystemBarsEffect(
        lightStatusBars = true,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )

    var showConfirmLeaveDialog by remember { mutableStateOf(false) }
    val isActivelyProcessing = state.processingError == null

    val handleBack = {
        if (isActivelyProcessing && state.activeScanId != null) {
            showConfirmLeaveDialog = true
        } else {
            onBackToScanner()
        }
    }
    BackHandler(onBack = handleBack)

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ScanUiTokens.CanvasTop,
                            ScanUiTokens.CanvasMid,
                            ScanUiTokens.CanvasBottom,
                        ),
                    ),
                ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_recipe_back),
                            contentDescription = stringResource(R.string.scan_processing_back_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.scan_processing_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.size(44.dp))
            }

            Spacer(Modifier.weight(0.5f))

            if (state.processingError == null) {
                ScanningPhotoCard(
                    photoUri = state.capturedUris.firstOrNull(),
                    currentPage = state.progressCurrentPage,
                    totalPages = state.capturedUris.size.coerceAtLeast(1),
                )

                Spacer(Modifier.height(32.dp))

                ProcessingStepperBlock(
                    stage = state.progressStage,
                    currentPage = state.progressCurrentPage,
                    totalPages = state.progressTotalPages,
                )
            } else {
                ProcessingErrorCard(
                    failure = state.processingError,
                    canRetryProcess = state.activeScanId != null,
                    onRetryProcess = onRetryProcess,
                    onRetake = onBackToScanner,
                )
            }

            Spacer(Modifier.weight(1f))
        }
    }

    if (showConfirmLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmLeaveDialog = false },
            containerColor = FridgeUiTokens.SheetSurface,
            title = {
                Text(
                    text = stringResource(R.string.scan_processing_cancel_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.scan_processing_cancel_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmLeaveDialog = false
                        onBackToScanner()
                    },
                ) {
                    Text(stringResource(R.string.scan_processing_cancel_leave))
                }
            },
            dismissButton = {
                Button(
                    onClick = { showConfirmLeaveDialog = false },
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.scan_processing_cancel_stay))
                }
            },
        )
    }
}

@Composable
private fun ScanningPhotoCard(
    photoUri: String?,
    currentPage: Int,
    totalPages: Int,
) {
    val isInspection = LocalInspectionMode.current
    val transition =
        if (!isInspection) {
            rememberInfiniteTransition(label = "scan-processing")
        } else {
            null
        }
    val tilt by transition?.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "card-tilt",
    ) ?: remember { mutableStateOf(-1.0f) }

    val scanProgress by transition?.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.95f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "card-laser",
    ) ?: remember { mutableStateOf(0.45f) }

    Box(
        modifier =
            Modifier
                .widthIn(max = 264.dp)
                .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        if (totalPages > 1) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.92f)
                        .aspectRatio(0.76f)
                        .graphicsLayer {
                            rotationZ = 4.5f
                            translationX = 10.dp.toPx()
                            translationY = 6.dp.toPx()
                        }.clip(MaterialTheme.shapes.extraLarge)
                        .background(ScanUiTokens.MintSurface)
                        .border(1.dp, ScanUiTokens.MintBorder, MaterialTheme.shapes.extraLarge),
            )
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.76f)
                    .graphicsLayer { rotationZ = tilt }
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge),
        ) {
            if (!photoUri.isNullOrBlank()) {
                AsyncImage(
                    model = photoUri,
                    contentDescription = stringResource(R.string.scan_processing_title),
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                            .clip(MaterialTheme.shapes.large),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(ScanUiTokens.MintSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_scan_receipt),
                        contentDescription = null,
                        tint = ScanUiTokens.Emerald,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }

            // 60/120fps Laser scan painted purely in Canvas (zero BoxWithConstraints / offset relayout)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val y = size.height * scanProgress
                val glowHeight = 44.dp.toPx()
                drawRect(
                    brush =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    ScanUiTokens.Emerald.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                            startY = y - glowHeight / 2f,
                            endY = y + glowHeight / 2f,
                        ),
                    topLeft = Offset(0f, y - glowHeight / 2f),
                    size = Size(size.width, glowHeight),
                )
                drawLine(
                    color = ScanUiTokens.Emerald,
                    start = Offset(10.dp.toPx(), y),
                    end = Offset(size.width - 10.dp.toPx(), y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            if (totalPages > 1) {
                Surface(
                    shape = CircleShape,
                    color = ScanUiTokens.Emerald,
                    contentColor = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.scan_processing_page_badge, currentPage, totalPages),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProcessingStepperBlock(
    stage: ScanProgressStage,
    currentPage: Int,
    totalPages: Int,
) {
    val activeStepIndex =
        when (stage) {
            ScanProgressStage.OPTIMIZING_AND_UPLOADING -> 0
            ScanProgressStage.READING_WITH_AI -> 1
            ScanProgressStage.AUDITING_AND_MATCHING -> 2
        }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { index ->
                Box(
                    modifier =
                        Modifier
                            .size(width = if (index == activeStepIndex) 32.dp else 14.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (index <= activeStepIndex) {
                                    ScanUiTokens.Emerald
                                } else {
                                    ScanUiTokens.MintBorder
                                },
                            ),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = ScanUiTokens.Emerald,
                strokeWidth = 2.5.dp,
            )
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 3 }) togetherWith
                        (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 3 })
                },
                label = "processing-stage-text",
            ) { currentStage ->
                val text =
                    when (currentStage) {
                        ScanProgressStage.OPTIMIZING_AND_UPLOADING -> {
                            stringResource(
                                R.string.scan_processing_step_upload,
                                currentPage,
                                totalPages.coerceAtLeast(1),
                            )
                        }

                        ScanProgressStage.READING_WITH_AI -> {
                            stringResource(R.string.scan_processing_step_ai)
                        }

                        ScanProgressStage.AUDITING_AND_MATCHING -> {
                            stringResource(R.string.scan_processing_step_audit)
                        }
                    }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Text(
            text = stringResource(R.string.scan_processing_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProcessingErrorCard(
    failure: ScanFailure,
    canRetryProcess: Boolean,
    onRetryProcess: () -> Unit,
    onRetake: () -> Unit,
) {
    FridgeWiseCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = fridgeWiseCardColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(FridgeUiTokens.ErrorBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_scan_warning),
                    contentDescription = null,
                    tint = FridgeUiTokens.ErrorFg,
                    modifier = Modifier.size(26.dp),
                )
            }

            Text(
                text = stringResource(R.string.scan_processing_error_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Text(
                text = failure.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(4.dp))

            val showProcessRetry =
                canRetryProcess &&
                    failure !is ScanFailure.QuotaExceeded &&
                    failure !is ScanFailure.Forbidden &&
                    failure !is ScanFailure.NoItemsDetected

            if (showProcessRetry) {
                Button(
                    onClick = onRetryProcess,
                    shape = CircleShape,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                ) {
                    Text(stringResource(R.string.scan_processing_retry_process))
                }
                OutlinedButton(
                    onClick = onRetake,
                    shape = CircleShape,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                ) {
                    Text(stringResource(R.string.scan_processing_retake))
                }
            } else {
                Button(
                    onClick = onRetake,
                    shape = CircleShape,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                ) {
                    Text(stringResource(R.string.scan_processing_retake))
                }
            }
        }
    }
}

@Preview(name = "Scan Processing · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ScanProcessingActivePreview() {
    FridgeWiseTheme {
        ScanProcessingScreen(
            state =
                ScanFlowUiState(
                    fridgeId = "f1",
                    fridgeName = "Tủ nhà",
                    sourceType = ScanSourceType.RECEIPT,
                    step = ScanFlowStep.PROCESSING,
                    capturedUris = listOf("content://page1", "content://page2"),
                    progressStage = ScanProgressStage.READING_WITH_AI,
                    progressCurrentPage = 2,
                    progressTotalPages = 2,
                ),
            onBackToScanner = {},
            onRetryProcess = {},
        )
    }
}

@Preview(name = "Scan Processing Error · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ScanProcessingErrorPreview() {
    FridgeWiseTheme {
        ScanProcessingScreen(
            state =
                ScanFlowUiState(
                    fridgeId = "f1",
                    fridgeName = "Tủ nhà",
                    sourceType = ScanSourceType.RECEIPT,
                    step = ScanFlowStep.PROCESSING,
                    activeScanId = "scan-123",
                    processingError = ScanFailure.ProviderUnavailable("AI đang quá tải, thử lại nhé."),
                ),
            onBackToScanner = {},
            onRetryProcess = {},
        )
    }
}
