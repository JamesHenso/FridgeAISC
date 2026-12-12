package com.fridgewise.app.feature.intake

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.recipe.pressScaleAnimation
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import java.io.File

@Composable
fun ScannerHostScreen(
    state: ScanFlowUiState,
    onClose: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onSwitchMode: (ScanSourceType) -> Unit,
    onToggleTorch: () -> Unit,
    onBeginCapture: () -> Boolean,
    onCaptureComplete: (Long, String) -> Unit,
    onCaptureFail: (Long, String) -> Unit,
    onReportCameraError: (String) -> Unit,
    onGallerySelected: (List<String>) -> Unit,
    onRemovePage: (String) -> Unit,
    onContinueReceipt: () -> Unit,
    captureGenerationProvider: () -> Long,
) {
    val isInspection = LocalInspectionMode.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    ChompSystemBarsEffect(
        lightStatusBars = false,
        lightNavigationBars = false,
        enforceNavContrast = false,
    )
    BackHandler(onBack = onClose)

    var hasCameraPermission by remember {
        mutableStateOf(
            isInspection ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraReady by remember { mutableStateOf(isInspection) }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasCameraPermission = granted
        }

    val multiGalleryLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.PickMultipleVisualMedia(ScanFlowViewModel.MAX_RECEIPT_PAGES),
        ) { uris ->
            if (uris.isNotEmpty()) {
                onGallerySelected(uris.map { it.toString() })
            }
        }

    val singleGalleryLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            uri?.let { onGallerySelected(listOf(it.toString())) }
        }

    LaunchedEffect(Unit) {
        if (!isInspection && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!isInspection) {
        DisposableEffect(lifecycleOwner) {
            val observer =
                LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasCameraPermission =
                            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    }
                }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val controller =
        remember(context, isInspection) {
            if (isInspection) {
                null
            } else {
                LifecycleCameraController(context).apply {
                    setEnabledUseCases(CameraController.IMAGE_CAPTURE)
                    imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                }
            }
        }

    val initErrorMsg = stringResource(R.string.scan_camera_init_error)
    val captureErrorMsg = stringResource(R.string.scan_camera_capture_error)
    val flashUnavailableMsg = stringResource(R.string.scan_camera_flash_unavailable)
    val flashErrorMsg = stringResource(R.string.scan_camera_flash_error)

    if (!isInspection && controller != null) {
        val executor = remember(context) { ContextCompat.getMainExecutor(context) }
        DisposableEffect(controller, lifecycleOwner, hasCameraPermission) {
            var active = true
            cameraReady = false
            if (hasCameraPermission) {
                val future = controller.initializationFuture
                future.addListener(
                    {
                        if (!active) return@addListener
                        try {
                            future.get()
                            controller.bindToLifecycle(lifecycleOwner)
                            cameraReady = true
                        } catch (_: Exception) {
                            onReportCameraError(initErrorMsg)
                        }
                    },
                    executor,
                )
            }
            onDispose {
                active = false
                controller.unbind()
            }
        }

        DisposableEffect(state.torchEnabled, cameraReady, controller) {
            var active = true
            if (cameraReady) {
                if (state.torchEnabled && controller.cameraInfo?.hasFlashUnit() != true) {
                    onReportCameraError(flashUnavailableMsg)
                } else {
                    val task = controller.enableTorch(state.torchEnabled)
                    task.addListener(
                        {
                            if (active) {
                                runCatching { task.get() }.onFailure { onReportCameraError(flashErrorMsg) }
                            }
                        },
                        executor,
                    )
                }
            }
            onDispose { active = false }
        }
    }

    ScannerScreen(
        state = state,
        hasCameraPermission = hasCameraPermission,
        cameraReady = cameraReady,
        onClose = onClose,
        onSwitchMode = onSwitchMode,
        onToggleTorch = onToggleTorch,
        onOpenGallery = {
            val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            if (state.sourceType == ScanSourceType.RECEIPT) {
                multiGalleryLauncher.launch(request)
            } else {
                singleGalleryLauncher.launch(request)
            }
        },
        onOpenSettings = { context.openAppSettings() },
        onCapture = {
            if (!isInspection && controller != null && cameraReady && onBeginCapture()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val generation = captureGenerationProvider()
                val executor = ContextCompat.getMainExecutor(context)
                try {
                    val file = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                    controller.takePicture(
                        ImageCapture.OutputFileOptions.Builder(file).build(),
                        executor,
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                onCaptureComplete(generation, Uri.fromFile(file).toString())
                            }

                            override fun onError(exception: ImageCaptureException) {
                                file.delete()
                                onCaptureFail(generation, captureErrorMsg)
                            }
                        },
                    )
                } catch (_: Exception) {
                    onCaptureFail(generation, captureErrorMsg)
                }
            }
        },
        onRemovePage = onRemovePage,
        onContinueReceipt = onContinueReceipt,
        cameraPreview = {
            if (!isInspection && hasCameraPermission && controller != null) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            this.controller = controller
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
    )
}

@Composable
fun ScannerScreen(
    state: ScanFlowUiState,
    hasCameraPermission: Boolean,
    cameraReady: Boolean,
    onClose: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onSwitchMode: (ScanSourceType) -> Unit,
    onToggleTorch: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    onCapture: () -> Unit,
    onRemovePage: (String) -> Unit,
    onContinueReceipt: () -> Unit,
    cameraPreview: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isReceipt = state.sourceType == ScanSourceType.RECEIPT
    val canCaptureMore = !isReceipt || state.capturedUris.size < ScanFlowViewModel.MAX_RECEIPT_PAGES

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        cameraPreview()

        ViewfinderCanvasOverlay(
            isReceipt = isReceipt,
            hasCapturedStrip = isReceipt && state.capturedUris.isNotEmpty(),
            animateLaser = hasCameraPermission && cameraReady && state.cameraError == null,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScannerTopBar(
                sourceType = state.sourceType,
                torchEnabled = state.torchEnabled,
                torchAvailable = hasCameraPermission && cameraReady,
                onClose = onClose,
                onToggleTorch = onToggleTorch,
            )

            Spacer(Modifier.height(10.dp))

            Surface(
                shape = CircleShape,
                color = ScanUiTokens.ViewfinderAccent,
                contentColor = ScanUiTokens.ViewfinderAccentText,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_scan),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text =
                            stringResource(
                                if (isReceipt) {
                                    R.string.scan_camera_badge_receipt
                                } else {
                                    R.string.scan_camera_badge_label
                                },
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (!hasCameraPermission) {
                    CameraPermissionCard(
                        onOpenSettings = onOpenSettings,
                        onOpenGallery = onOpenGallery,
                    )
                } else if (!cameraReady && state.cameraError == null) {
                    CircularProgressIndicator(color = ScanUiTokens.ViewfinderAccent)
                }

                state.cameraError?.let { errorMsg ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = ScanUiTokens.CameraPillBg,
                        border = BorderStroke(1.dp, ScanUiTokens.CameraHintBorder),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = errorMsg,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = ScanUiTokens.CameraPillBg,
                border = BorderStroke(1.dp, ScanUiTokens.CameraHintBorder),
            ) {
                Text(
                    text =
                        stringResource(
                            if (isReceipt) {
                                R.string.scan_camera_hint_receipt
                            } else {
                                R.string.scan_camera_hint_label
                            },
                        ),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            AnimatedVisibility(
                visible = isReceipt && state.capturedUris.isNotEmpty(),
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 },
            ) {
                CapturedPagesStrip(
                    uris = state.capturedUris,
                    onRemove = onRemovePage,
                    onContinue = onContinueReceipt,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            Spacer(Modifier.height(12.dp))

            ScannerBottomBar(
                isCapturing = state.isCapturing,
                captureEnabled = hasCameraPermission && cameraReady && canCaptureMore && !state.isCapturing,
                onOpenGallery = onOpenGallery,
                onCapture = onCapture,
            )

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ScannerTopBar(
    sourceType: ScanSourceType,
    torchEnabled: Boolean,
    torchAvailable: Boolean,
    onClose: () -> Unit,
    onToggleTorch: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onClose,
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ScanUiTokens.CameraControlBg)
                    .testTag("scanCloseBtn"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_recipe_close),
                contentDescription = stringResource(R.string.scan_camera_close_cd),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }

        Text(
            text =
                stringResource(
                    if (sourceType == ScanSourceType.RECEIPT) {
                        R.string.scan_mode_receipt
                    } else {
                        R.string.scan_mode_label
                    },
                ),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )

        IconToggleButton(
            checked = torchEnabled,
            onCheckedChange = { onToggleTorch() },
            enabled = torchAvailable,
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (torchEnabled) {
                            ScanUiTokens.ViewfinderAccent
                        } else {
                            ScanUiTokens.CameraControlBg
                        },
                    ),
        ) {
            Icon(
                painter =
                    painterResource(
                        if (torchEnabled) R.drawable.ic_scan_flash_on else R.drawable.ic_scan_flash_off,
                    ),
                contentDescription = stringResource(R.string.scan_camera_flash_cd),
                tint = if (torchEnabled) ScanUiTokens.ViewfinderAccentText else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ViewfinderCanvasOverlay(
    isReceipt: Boolean,
    hasCapturedStrip: Boolean,
    animateLaser: Boolean,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val laserProgress =
        if (animateLaser && !isInspection) {
            val transition = rememberInfiniteTransition(label = "scanner-laser")
            transition
                .animateFloat(
                    initialValue = 0.08f,
                    targetValue = 0.92f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 2200, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "scanner-laser-pos",
                ).value
        } else {
            0.35f
        }

    Canvas(
        modifier =
            modifier.graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        val frameWidth = if (isReceipt) size.width * 0.84f else size.width * 0.86f
        val frameHeight =
            when {
                isReceipt && hasCapturedStrip -> (size.height * 0.39f).coerceAtMost(frameWidth * 1.2f)
                isReceipt -> (size.height * 0.48f).coerceAtMost(frameWidth * 1.45f)
                else -> (frameWidth * 0.75f).coerceAtMost(size.height * 0.34f)
            }
        val frameLeft = (size.width - frameWidth) / 2f
        val verticalShift = if (hasCapturedStrip) size.height * 0.09f else size.height * 0.04f
        val frameTop = (size.height - frameHeight) / 2f - verticalShift
        val frameRect = Rect(frameLeft, frameTop, frameLeft + frameWidth, frameTop + frameHeight)
        val cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())

        drawRect(color = ScanUiTokens.CameraScrim)

        drawRoundRect(
            color = Color.Transparent,
            topLeft = frameRect.topLeft,
            size = frameRect.size,
            cornerRadius = cornerRadius,
            blendMode = BlendMode.Clear,
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.24f),
            topLeft = frameRect.topLeft,
            size = frameRect.size,
            cornerRadius = cornerRadius,
            style = Stroke(width = 1.dp.toPx()),
        )

        // 4 Emerald corner brackets
        val bracketLen = 28.dp.toPx()
        val r = 20.dp.toPx()
        val stroke =
            Stroke(
                width = 4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )

        val bracketsPath =
            Path().apply {
                // Top-left
                moveTo(frameRect.left, frameRect.top + bracketLen)
                lineTo(frameRect.left, frameRect.top + r)
                quadraticTo(frameRect.left, frameRect.top, frameRect.left + r, frameRect.top)
                lineTo(frameRect.left + bracketLen, frameRect.top)

                // Top-right
                moveTo(frameRect.right - bracketLen, frameRect.top)
                lineTo(frameRect.right - r, frameRect.top)
                quadraticTo(frameRect.right, frameRect.top, frameRect.right, frameRect.top + r)
                lineTo(frameRect.right, frameRect.top + bracketLen)

                // Bottom-left
                moveTo(frameRect.left, frameRect.bottom - bracketLen)
                lineTo(frameRect.left, frameRect.bottom - r)
                quadraticTo(frameRect.left, frameRect.bottom, frameRect.left + r, frameRect.bottom)
                lineTo(frameRect.left + bracketLen, frameRect.bottom)

                // Bottom-right
                moveTo(frameRect.right - bracketLen, frameRect.bottom)
                lineTo(frameRect.right - r, frameRect.bottom)
                quadraticTo(frameRect.right, frameRect.bottom, frameRect.right, frameRect.bottom - r)
                lineTo(frameRect.right, frameRect.bottom - bracketLen)
            }
        drawPath(bracketsPath, color = ScanUiTokens.ViewfinderAccent, style = stroke)

        if (animateLaser) {
            val laserY = frameRect.top + frameRect.height * laserProgress
            val glowHeight = 28.dp.toPx()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ScanUiTokens.LaserGlow, Color.Transparent),
                        startY = laserY - glowHeight / 2f,
                        endY = laserY + glowHeight / 2f,
                    ),
                topLeft = Offset(frameRect.left + 12.dp.toPx(), laserY - glowHeight / 2f),
                size = Size(frameRect.width - 24.dp.toPx(), glowHeight),
            )
            drawLine(
                color = ScanUiTokens.LaserCore,
                start = Offset(frameRect.left + 12.dp.toPx(), laserY),
                end = Offset(frameRect.right - 12.dp.toPx(), laserY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun CapturedPagesStrip(
    uris: List<String>,
    onRemove: (String) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val continueInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = ScanUiTokens.CameraPillBg,
        border = BorderStroke(1.dp, ScanUiTokens.CameraHintBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                itemsIndexed(uris, key = { index, uri -> "$index::$uri" }) { index, uri ->
                    Box(modifier = Modifier.size(width = 48.dp, height = 62.dp)) {
                        AsyncImage(
                            model = uri,
                            contentDescription =
                                stringResource(
                                    R.string.scan_camera_page_badge,
                                    index + 1,
                                    ScanFlowViewModel.MAX_RECEIPT_PAGES,
                                ),
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, ScanUiTokens.ViewfinderAccent, RoundedCornerShape(10.dp)),
                        )
                        Surface(
                            shape = CircleShape,
                            color = ScanUiTokens.CameraPillBg,
                            modifier =
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 3.dp),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        R.string.scan_camera_page_badge,
                                        index + 1,
                                        ScanFlowViewModel.MAX_RECEIPT_PAGES,
                                    ),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.78f))
                                    .clickable(role = Role.Button) { onRemove(uri) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_recipe_close),
                                contentDescription = stringResource(R.string.scan_camera_remove_page_cd, index + 1),
                                tint = Color.White,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onContinue,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ScanUiTokens.ViewfinderAccent,
                        contentColor = ScanUiTokens.ViewfinderAccentText,
                    ),
                contentPadding = PaddingValues(0.dp),
                modifier =
                    Modifier
                        .size(48.dp)
                        .pressScaleAnimation(interactionSource = continueInteraction, pressedScale = 0.94f)
                        .testTag("scanContinueBtn"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_scan_arrow_forward),
                    contentDescription = stringResource(R.string.scan_camera_continue_count, uris.size),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ScannerBottomBar(
    isCapturing: Boolean,
    captureEnabled: Boolean,
    onOpenGallery: () -> Unit,
    onCapture: () -> Unit,
) {
    val shutterInteraction = remember { MutableInteractionSource() }
    val galleryInteraction = remember { MutableInteractionSource() }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(88.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onOpenGallery,
            enabled = !isCapturing,
            shape = CircleShape,
            color = ScanUiTokens.CameraControlBg,
            border = BorderStroke(1.dp, ScanUiTokens.CameraHintBorder),
            modifier =
                Modifier
                    .size(48.dp)
                    .align(Alignment.CenterStart)
                    .pressScaleAnimation(interactionSource = galleryInteraction, pressedScale = 0.94f)
                    .testTag("scanGalleryBtn"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_scan_gallery),
                    contentDescription = stringResource(R.string.scan_camera_gallery_label),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Surface(
            onClick = onCapture,
            enabled = captureEnabled,
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(3.dp, Color.White),
            interactionSource = shutterInteraction,
            modifier =
                Modifier
                    .size(72.dp)
                    .pressScaleAnimation(interactionSource = shutterInteraction, pressedScale = 0.90f)
                    .testTag("scanShutterBtn"),
        ) {
            Box(
                modifier =
                    Modifier
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (captureEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color.Black,
                        strokeWidth = 2.5.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionCard(
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = ScanUiTokens.CameraPillBg,
        border = BorderStroke(1.dp, ScanUiTokens.CameraHintBorder),
        modifier = Modifier.padding(horizontal = 24.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.scan_camera_permission_message),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onOpenSettings) {
                    Text(
                        text = stringResource(R.string.scan_camera_permission_settings),
                        color = ScanUiTokens.ViewfinderAccent,
                    )
                }
                Button(
                    onClick = onOpenGallery,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = ScanUiTokens.ViewfinderAccent,
                            contentColor = ScanUiTokens.ViewfinderAccentText,
                        ),
                ) {
                    Text(stringResource(R.string.scan_camera_gallery_label))
                }
            }
        }
    }
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        ),
    )
}

@Preview(name = "Scanner Receipt · Dark Overlay", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ScannerReceiptPreview() {
    FridgeWiseTheme {
        ScannerScreen(
            state =
                ScanFlowUiState(
                    fridgeId = "f1",
                    fridgeName = "Tủ nhà",
                    sourceType = ScanSourceType.RECEIPT,
                ),
            hasCameraPermission = true,
            cameraReady = true,
            onClose = {},
            onSwitchMode = {},
            onToggleTorch = {},
            onOpenGallery = {},
            onOpenSettings = {},
            onCapture = {},
            onRemovePage = {},
            onContinueReceipt = {},
            cameraPreview = { Box(Modifier.fillMaxSize().background(Color(0xFF1F2B25))) },
        )
    }
}

@Preview(name = "Scanner Label · Dark Overlay", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ScannerLabelPreview() {
    FridgeWiseTheme {
        ScannerScreen(
            state =
                ScanFlowUiState(
                    fridgeId = "f1",
                    fridgeName = "Tủ nhà",
                    sourceType = ScanSourceType.PRODUCT_LABEL,
                ),
            hasCameraPermission = true,
            cameraReady = true,
            onClose = {},
            onSwitchMode = {},
            onToggleTorch = {},
            onOpenGallery = {},
            onOpenSettings = {},
            onCapture = {},
            onRemovePage = {},
            onContinueReceipt = {},
            cameraPreview = { Box(Modifier.fillMaxSize().background(Color(0xFF1F2B25))) },
        )
    }
}
