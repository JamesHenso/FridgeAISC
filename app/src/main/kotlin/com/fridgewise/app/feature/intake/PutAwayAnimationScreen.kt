package com.fridgewise.app.feature.intake

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.feature.recipe.RecipeUiTokens
import com.fridgewise.app.ui.components.FridgeWiseCard
import com.fridgewise.app.ui.components.fridgeWiseCardColors
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlin.math.roundToInt

@Composable
fun PutAwayAnimationScreen(
    fridgeName: String,
    items: List<ScanItem>,
    saved: Boolean,
    savedCount: Int,
    error: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val haptic = LocalHapticFeedback.current
    val activeItems =
        remember(items) {
            items.filter { it.reviewStatus != ScanItemReviewStatus.SKIPPED }
        }
    val displayTotal = if (saved && savedCount > 0) savedCount else activeItems.size.coerceAtLeast(1)

    ChompSystemBarsEffect(
        lightStatusBars = true,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )
    BackHandler(enabled = error != null, onBack = onBack)

    val ambientTransition =
        if (!isInspection) {
            rememberInfiniteTransition(label = "putaway-ambient")
        } else {
            null
        }
    val drift by ambientTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "putaway-drift",
    ) ?: remember { mutableStateOf(0.4f) }

    val glow by ambientTransition?.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "putaway-glow",
    ) ?: remember { mutableStateOf(0.75f) }

    // Synchronize progress with real confirm_scan API:
    // Fly chips up to 85% while confirming, then finish to 100% + close hinged door on 200 OK.
    val progress = remember { Animatable(if (isInspection) (if (saved) 1f else 0.72f) else 0f) }
    LaunchedEffect(activeItems, error, isInspection) {
        if (!isInspection && error == null && !saved) {
            progress.snapTo(0f)
            progress.animateTo(0.85f, tween(durationMillis = 1250, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(saved, isInspection) {
        if (saved && !isInspection) {
            progress.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val doorCloseProgress by animateFloatAsState(
        targetValue = if (saved) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "putaway-door-3d",
    )

    val currentProgress = progress.value
    val landed =
        if (saved) {
            displayTotal
        } else {
            (currentProgress * displayTotal).roundToInt().coerceIn(0, displayTotal)
        }

    val stageHeadline =
        when {
            error != null -> stringResource(R.string.scan_putaway_stage_error)
            saved -> stringResource(R.string.scan_putaway_stage_done, displayTotal, fridgeName)
            currentProgress < 0.35f -> stringResource(R.string.scan_putaway_stage_sorting)
            currentProgress < 0.85f -> stringResource(R.string.scan_putaway_stage_placing)
            else -> stringResource(R.string.scan_putaway_stage_finishing)
        }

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
        AmbientBlobs(drift = drift, glow = glow)

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, ScanUiTokens.MintBorder),
                modifier = Modifier.padding(top = 14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fridge_kitchen),
                        contentDescription = null,
                        tint = ScanUiTokens.Emerald,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.scan_putaway_pill, fridgeName),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FridgeUiTokens.ForestInk,
                    )
                }
            }

            Spacer(Modifier.weight(0.25f))

            FridgeScene(
                items = activeItems,
                progress = currentProgress,
                saved = saved,
                doorClosed = doorCloseProgress,
                glow = glow,
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = stageHeadline,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Text(
                text =
                    when {
                        error != null -> stringResource(R.string.scan_putaway_subtitle_error)
                        saved -> stringResource(R.string.scan_putaway_subtitle_done)
                        else -> stringResource(R.string.scan_putaway_subtitle_active, displayTotal)
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )

            Spacer(Modifier.height(20.dp))

            if (error == null) {
                LinearProgressIndicator(
                    progress = { if (saved) 1f else currentProgress },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    color = ScanUiTokens.Emerald,
                    trackColor = ScanUiTokens.MintSurface,
                    drawStopIndicator = {},
                )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text =
                            stringResource(
                                if (saved) {
                                    R.string.scan_putaway_progress_done
                                } else {
                                    R.string.scan_putaway_progress_label
                                },
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.scan_putaway_count, landed, displayTotal),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ScanUiTokens.Emerald,
                    )
                }
            } else {
                PutAwayErrorCard(
                    message = error,
                    onRetry = onRetry,
                    onBack = onBack,
                )
            }

            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun AmbientBlobs(
    drift: Float,
    glow: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val topCenter = Offset(size.width * (0.18f + drift * 0.08f), size.height * 0.14f)
        val topRadius = size.minDimension * (0.42f + glow * 0.08f)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(FridgeUiTokens.CanvasAmbientGlow.copy(alpha = 0.55f), Color.Transparent),
                    center = topCenter,
                    radius = topRadius,
                ),
            radius = topRadius,
            center = topCenter,
        )

        val sideCenter = Offset(size.width * (0.86f - drift * 0.1f), size.height * (0.58f + drift * 0.06f))
        val sideRadius = size.minDimension * 0.48f
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(ScanUiTokens.Emerald.copy(alpha = 0.14f), Color.Transparent),
                    center = sideCenter,
                    radius = sideRadius,
                ),
            radius = sideRadius,
            center = sideCenter,
        )
    }
}

@Composable
private fun FridgeScene(
    items: List<ScanItem>,
    progress: Float,
    saved: Boolean,
    doorClosed: Float,
    glow: Float,
    modifier: Modifier = Modifier,
) {
    val shownItems = remember(items) { items.take(9) }
    val fridgeWidth = 236.dp
    val fridgeHeight = 306.dp
    val chipSize = 40.dp
    val density = LocalDensity.current
    val fridgeWidthPx = with(density) { fridgeWidth.toPx() }
    val fridgeHeightPx = with(density) { fridgeHeight.toPx() }
    val chipSizePx = with(density) { chipSize.toPx() }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(fridgeHeight + 52.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Soft ambient glow behind the fridge
        Box(
            modifier =
                Modifier
                    .padding(top = 14.dp)
                    .size(fridgeWidth + 36.dp, fridgeHeight)
                    .graphicsLayer { alpha = 0.35f + glow * 0.35f }
                    .clip(RoundedCornerShape(42.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(FridgeUiTokens.CanvasAmbientGlow.copy(alpha = 0.78f), Color.Transparent),
                        ),
                    ),
        )

        // Interior + flying chips container
        Box(
            modifier =
                Modifier
                    .padding(top = 12.dp)
                    .size(fridgeWidth, fridgeHeight),
        ) {
            FridgeInterior(width = fridgeWidth, height = fridgeHeight)

            shownItems.forEachIndexed { index, item ->
                val column = index % 3
                val row = index / 3
                val stagger = 0.07f
                val span = (1f - stagger * (shownItems.size - 1).coerceAtLeast(1)).coerceAtLeast(0.35f)
                val eased =
                    FastOutSlowInEasing.transform(((progress - index * stagger) / span).coerceIn(0f, 1f))
                val startX = 0.5f + (column - 1) * 0.22f
                val startY = 1.15f + row * 0.04f
                val targetX = 0.5f + (column - 1) * 0.24f
                val targetY = 0.36f + row * 0.22f
                val controlX = (startX + targetX) / 2f + if (column == 2) 0.16f else -0.14f
                val controlY = minOf(startY, targetY) - 0.26f
                val xFraction = quadratic(startX, controlX, targetX, eased)
                val yFraction = quadratic(startY, controlY, targetY, eased)
                val backdropColor =
                    RecipeUiTokens.PlateBackdrops[index % RecipeUiTokens.PlateBackdrops.size]

                Box(
                    modifier =
                        Modifier
                            .size(chipSize)
                            .graphicsLayer {
                                translationX = fridgeWidthPx * xFraction - chipSizePx * 0.5f
                                translationY = fridgeHeightPx * yFraction - chipSizePx * 0.5f
                                alpha = (eased * 4f).coerceIn(0f, 1f) * (1f - doorClosed * 0.85f)
                                val chipScale = 0.55f + eased * 0.45f
                                scaleX = chipScale
                                scaleY = chipScale
                                rotationZ = (1f - eased) * if (column % 2 == 0) -14f else 14f
                            },
                ) {
                    FoodChip(item = item, backdropColor = backdropColor, size = chipSize)
                }
            }

            // 3D Hinged Fridge Door rotating around left hinge (TransformOrigin(0f, 0.5f))
            Box(
                modifier =
                    Modifier
                        .size(fridgeWidth, fridgeHeight)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            cameraDistance = 14f * density.density
                            rotationY = -88f * (1f - doorClosed)
                            alpha = (doorClosed * 1.4f).coerceIn(0f, 1f)
                        }.clip(MaterialTheme.shapes.extraLarge)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    FridgeUiTokens.CardSurface,
                                    FridgeUiTokens.MintSurfaceTop,
                                ),
                            ),
                        ).border(1.5.dp, FridgeUiTokens.CardOutline, MaterialTheme.shapes.extraLarge),
            ) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .graphicsLayer { translationY = fridgeHeightPx * 0.25f }
                            .height(1.dp)
                            .background(FridgeUiTokens.CardOutline),
                )
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .graphicsLayer { translationX = (-16).dp.toPx() }
                            .width(7.dp)
                            .height(fridgeHeight * 0.26f)
                            .clip(CircleShape)
                            .background(ScanUiTokens.Emerald),
                )
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(fridgeHeight * 0.45f)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
                                ),
                            ),
                )
            }
        }

        AnimatedVisibility(
            visible = saved,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationX = fridgeWidthPx * 0.44f
                        translationY = 0f
                    },
            enter =
                fadeIn(tween(220)) +
                    scaleIn(
                        initialScale = 0.35f,
                        animationSpec =
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(ScanUiTokens.Emerald)
                        .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fridge_check),
                    contentDescription = stringResource(R.string.scan_putaway_check_cd),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun FridgeInterior(
    width: Dp,
    height: Dp,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Box(
        modifier =
            Modifier
                .size(width, height)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FridgeUiTokens.MintSurfaceTop,
                            FridgeUiTokens.MintSurfaceBottom,
                        ),
                    ),
                ).border(1.5.dp, FridgeUiTokens.MintBorder, shape),
    ) {
        // Freezer zone at the top
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.24f)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                FridgeUiTokens.SnowflakeBgTop,
                                FridgeUiTokens.SnowflakeBgBottom,
                            ),
                        ),
                    ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_fridge_snowflake),
                contentDescription = null,
                tint = FridgeUiTokens.SnowflakeTint.copy(alpha = 0.85f),
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .size(24.dp),
            )
        }

        // Frosted glass shelves
        Canvas(modifier = Modifier.fillMaxSize()) {
            listOf(0.24f, 0.48f, 0.72f).forEach { fraction ->
                val y = size.height * fraction
                drawLine(
                    color = Color.White.copy(alpha = 0.88f),
                    start = Offset(10.dp.toPx(), y),
                    end = Offset(size.width - 10.dp.toPx(), y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = FridgeUiTokens.MintBorder,
                    start = Offset(10.dp.toPx(), y + 2.5.dp.toPx()),
                    end = Offset(size.width - 10.dp.toPx(), y + 2.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }
    }
}

@Composable
private fun FoodChip(
    item: ScanItem,
    backdropColor: Color,
    size: Dp,
) {
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(backdropColor)
                .border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!item.imageUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = item.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(5.dp),
                loading = { FoodChipFallback(item.name) },
                error = { FoodChipFallback(item.name) },
            )
        } else {
            FoodChipFallback(item.name)
        }
    }
}

@Composable
private fun FoodChipFallback(name: String) {
    val letter =
        name
            .trim()
            .take(1)
            .uppercase()
    if (letter.isNotEmpty()) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = FridgeUiTokens.ForestInk,
        )
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_recipe_ingredients),
            contentDescription = null,
            tint = FridgeUiTokens.ForestInk,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun PutAwayErrorCard(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    FridgeWiseCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = fridgeWiseCardColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.scan_putaway_back))
                }
                Button(
                    onClick = onRetry,
                    shape = CircleShape,
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.scan_putaway_retry),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

private fun quadratic(
    start: Float,
    control: Float,
    end: Float,
    t: Float,
): Float {
    val inverse = 1f - t
    return inverse * inverse * start + 2f * inverse * t * control + t * t * end
}

private fun previewScanItems(): List<ScanItem> =
    listOf("Thịt ba chỉ", "Cà chua", "Sữa tươi", "Trứng gà", "Rau muống").mapIndexed { idx, label ->
        ScanItem(
            id = "p-$idx",
            lineNumber = idx + 1,
            ingredientId = null,
            ingredientName = null,
            rawName = label,
            name = label,
            qtyDisplay = 1.0,
            unitDisplay = "gói",
            qtyBase = null,
            baseUnit = null,
            conversionStatus = ScanConversionStatus.UNKNOWN,
            expiryDate = null,
            expirySource = ScanExpirySource.NONE,
            purchasedAt = null,
            unitPriceVnd = 25000,
            priceVnd = 25000,
            sourceType = ScanSourceType.RECEIPT,
            matchStatus = ScanItemMatchStatus.AUTO_MATCHED,
            reviewStatus = ScanItemReviewStatus.APPROVED,
            skipReason = null,
            auditFlags = emptyList(),
            confidenceScore = 0.95,
        )
    }

@Preview(name = "PutAway Active · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PutAwayActivePreview() {
    FridgeWiseTheme {
        PutAwayAnimationScreen(
            fridgeName = "Tủ nhà",
            items = previewScanItems(),
            saved = false,
            savedCount = 5,
            error = null,
            onRetry = {},
            onBack = {},
        )
    }
}

@Preview(name = "PutAway Saved · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PutAwaySavedPreview() {
    FridgeWiseTheme {
        PutAwayAnimationScreen(
            fridgeName = "Tủ nhà",
            items = previewScanItems(),
            saved = true,
            savedCount = 5,
            error = null,
            onRetry = {},
            onBack = {},
        )
    }
}

@Preview(name = "PutAway Error · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PutAwayErrorPreview() {
    FridgeWiseTheme {
        PutAwayAnimationScreen(
            fridgeName = "Tủ nhà",
            items = previewScanItems(),
            saved = false,
            savedCount = 5,
            error = "Mất kết nối mạng khi lưu vào tủ lạnh.",
            onRetry = {},
            onBack = {},
        )
    }
}
