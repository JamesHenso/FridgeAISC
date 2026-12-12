package com.fridgewise.app.feature.report

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.isReducedMotionEnabled
import com.fridgewise.app.feature.report.domain.ReportTimeBucket
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
internal data class DonutSlice(
    val category: String,
    val weight: Float,
    val color: Color,
)

/**
 * Smooth cubic-Bezier area sparkline for the KPI Spending card (Template 1).
 * Draws a green trend line with a soft vertical gradient fill underneath.
 */
@Composable
internal fun SpendingSparklineChart(
    values: List<Long>,
    modifier: Modifier = Modifier,
) {
    if (values.size < 2) return

    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    val dataSignature = remember(values) { values.joinToString(",") }
    val animProgress = remember { Animatable(if (skipAnimation) 1f else 0f) }

    LaunchedEffect(dataSignature, skipAnimation) {
        if (skipAnimation) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            )
        }
    }

    val cd = stringResource(R.string.report_sparkline_cd)

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(52.dp)
                .semantics { contentDescription = cd },
    ) {
        val topPad = 8.dp.toPx()
        val bottomPad = 6.dp.toPx()
        val horizPad = 6.dp.toPx()
        val chartW = (size.width - horizPad * 2f).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        val minVal = values.minOrNull() ?: 0L
        val maxVal = values.maxOrNull() ?: 0L
        val range = (maxVal - minVal).toFloat()

        val points =
            values.mapIndexed { idx, value ->
                val x = horizPad + (idx.toFloat() / (values.size - 1).toFloat()) * chartW
                val normalized =
                    if (range <= 0f) {
                        0.5f
                    } else {
                        ((value - minVal).toFloat() / range).coerceIn(0f, 1f)
                    }
                val y = topPad + (1f - normalized) * chartH
                Offset(x, y)
            }

        val linePath =
            Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val controlX = (p0.x + p1.x) / 2f
                    cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                }
            }

        val fillPath =
            Path().apply {
                addPath(linePath)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }

        val fillBrush =
            Brush.verticalGradient(
                colors =
                    listOf(
                        ReportUiTokens.PrimaryGreen.copy(alpha = 0.22f),
                        ReportUiTokens.PrimaryGreen.copy(alpha = 0.0f),
                    ),
                startY = topPad,
                endY = size.height,
            )

        val revealRight = size.width * animProgress.value
        clipRect(left = 0f, top = 0f, right = revealRight, bottom = size.height) {
            drawPath(path = fillPath, brush = fillBrush)
            drawPath(
                path = linePath,
                color = ReportUiTokens.PrimaryGreen,
                style =
                    Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
            )
        }

        if (animProgress.value >= 0.96f) {
            val endPt = points.last()
            drawCircle(
                color = ReportUiTokens.PrimaryGreen.copy(alpha = 0.18f),
                radius = 7.dp.toPx(),
                center = endPt,
            )
            drawCircle(
                color = Color.White,
                radius = 4.5.dp.toPx(),
                center = endPt,
            )
            drawCircle(
                color = ReportUiTokens.PrimaryGreen,
                radius = 2.8.dp.toPx(),
                center = endPt,
            )
        }
    }
}

/**
 * 180-degree semi-circular waste rate gauge (Template 1 — Spend Percentage).
 * Features a 4-point gradient sweep, floating marker with halo, and a tracking callout chip.
 */
@Composable
internal fun WasteGaugeChart(
    wasteRatePercent: Float,
    totalPurchasedVnd: Long,
    totalWastedVnd: Long,
    healthLabel: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    var played by remember { mutableStateOf(skipAnimation) }
    LaunchedEffect(Unit) { played = true }

    val targetFraction = if (played) (wasteRatePercent / 100f).coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (skipAnimation) tween(0) else tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "WasteGaugeSweep",
    )

    val textMeasurer = rememberTextMeasurer()
    val calloutText = remember(totalWastedVnd) { formatVndCompact(totalWastedVnd) }
    val calloutTextStyle =
        remember {
            TextStyle(
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = ReportUiTokens.TextPrimary,
                fontFeatureSettings = "tnum",
            )
        }

    val cd =
        stringResource(
            R.string.report_gauge_cd,
            wasteRatePercent.roundToInt(),
            formatVnd(totalPurchasedVnd),
            healthLabel,
        )

    Column(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = cd },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(194.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                val strokePx = 20.dp.toPx()
                val topReservePx = 38.dp.toPx()
                val bottomReservePx = 12.dp.toPx()
                val maxRadiusByWidth = (size.width - strokePx * 2f) / 2f
                val maxRadiusByHeight = size.height - topReservePx - bottomReservePx - strokePx / 2f
                val radius = minOf(maxRadiusByWidth, maxRadiusByHeight).coerceAtLeast(48f)
                val diameter = radius * 2f
                val centerX = size.width / 2f
                val centerY = size.height - bottomReservePx - strokePx / 2f
                val arcTopLeft = Offset(centerX - radius, centerY - radius)
                val arcSize = Size(diameter, diameter)

                // Background track
                drawArc(
                    color = ReportUiTokens.GaugeTrack,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )

                // 4-point vibrant light-mode gradient
                val sweepBrush =
                    Brush.horizontalGradient(
                        colors =
                            listOf(
                                ReportUiTokens.GaugeHealthy,
                                ReportUiTokens.GaugeMid,
                                ReportUiTokens.GaugeWarning,
                                ReportUiTokens.GaugeDanger,
                            ),
                        startX = arcTopLeft.x,
                        endX = arcTopLeft.x + diameter,
                    )

                val sweepDegrees =
                    (180f * animatedFraction).coerceAtLeast(if (wasteRatePercent > 0f && played) 4f else 0f)
                if (sweepDegrees > 0f) {
                    drawArc(
                        brush = sweepBrush,
                        startAngle = 180f,
                        sweepAngle = sweepDegrees,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }

                // Floating marker dot along the semicircle
                val angleRad = PI + (animatedFraction * PI)
                val dotCenter =
                    Offset(
                        x = centerX + (radius * cos(angleRad)).toFloat(),
                        y = centerY + (radius * sin(angleRad)).toFloat(),
                    )
                val markerColor =
                    when {
                        wasteRatePercent < 10f -> ReportUiTokens.GaugeHealthy
                        wasteRatePercent <= 25f -> ReportUiTokens.GaugeWarning
                        else -> ReportUiTokens.GaugeDanger
                    }

                // Soft colored halo + crisp white ring + core dot
                drawCircle(
                    color = markerColor.copy(alpha = 0.22f),
                    radius = strokePx * 0.84f,
                    center = dotCenter,
                )
                drawCircle(
                    color = Color.White,
                    radius = strokePx * 0.58f,
                    center = dotCenter,
                )
                drawCircle(
                    color = markerColor,
                    radius = strokePx * 0.34f,
                    center = dotCenter,
                )

                // Floating callout chip showing wasted amount near the marker
                val textLayout = textMeasurer.measure(text = calloutText, style = calloutTextStyle)
                val chipPadH = 8.dp.toPx()
                val chipPadV = 4.dp.toPx()
                val chipW = textLayout.size.width + chipPadH * 2f
                val chipH = textLayout.size.height + chipPadV * 2f
                val chipGap = strokePx * 0.88f

                val rawChipX = dotCenter.x - chipW / 2f
                val clampedChipX =
                    rawChipX.coerceIn(
                        4.dp.toPx(),
                        (size.width - chipW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()),
                    )
                val rawChipY = dotCenter.y - chipGap - chipH
                val clampedChipY =
                    rawChipY.coerceIn(
                        2.dp.toPx(),
                        (centerY - chipH - 4.dp.toPx()).coerceAtLeast(2.dp.toPx()),
                    )
                val chipCorner = CornerRadius(chipH / 2f, chipH / 2f)

                // Subtle drop shadow for callout chip
                drawRoundRect(
                    color = ReportUiTokens.CardShadowSpot,
                    topLeft = Offset(clampedChipX, clampedChipY + 2.dp.toPx()),
                    size = Size(chipW, chipH),
                    cornerRadius = chipCorner,
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(clampedChipX, clampedChipY),
                    size = Size(chipW, chipH),
                    cornerRadius = chipCorner,
                )
                drawRoundRect(
                    color = markerColor.copy(alpha = 0.28f),
                    topLeft = Offset(clampedChipX, clampedChipY),
                    size = Size(chipW, chipH),
                    cornerRadius = chipCorner,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawText(
                    textLayoutResult = textLayout,
                    topLeft = Offset(clampedChipX + chipPadH, clampedChipY + chipPadV),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Text(
                    text = "${wasteRatePercent.roundToInt()}%",
                    style =
                        MaterialTheme.typography.displaySmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontSize = 36.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = ReportUiTokens.TextPrimary,
                )
                Text(
                    text = stringResource(R.string.report_gauge_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = ReportUiTokens.TextSecondary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatVnd(0L),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = ReportUiTokens.TextSecondary,
            )
            Text(
                text = formatVnd(totalPurchasedVnd),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = ReportUiTokens.TextSecondary,
            )
        }
    }
}

/**
 * Interactive stacked vertical capsule bar chart (Template 2):
 * bottom green capsule = usable/consumed share, top warm/red capsule = discarded waste share.
 */
@Composable
internal fun SpendingTrendBarChart(
    buckets: List<ReportTimeBucket>,
    selectedIndex: Int,
    onSelectBucket: (Int) -> Unit,
    selectedBucketTitle: String,
    modifier: Modifier = Modifier,
) {
    if (buckets.isEmpty()) return

    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    val safeSelected = selectedIndex.coerceIn(0, buckets.lastIndex)
    val maxTotal =
        buckets.maxOfOrNull { max(it.purchasedVnd, it.consumedVnd + it.discardedVnd) }?.coerceAtLeast(1L) ?: 1L

    val bucketSignature =
        remember(buckets) {
            buckets.joinToString("|") { "${it.bucketKey}:${it.purchasedVnd}:${it.consumedVnd}:${it.discardedVnd}" }
        }
    val animProgress = remember { Animatable(if (skipAnimation) 1f else 0f) }

    LaunchedEffect(bucketSignature, skipAnimation) {
        if (skipAnimation) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            )
        }
    }

    val cd = stringResource(R.string.report_trend_cd, selectedBucketTitle)

    Column(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = cd },
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .pointerInput(buckets) {
                        detectTapGestures { offset ->
                            if (buckets.isEmpty() || size.width <= 0) return@detectTapGestures
                            val slotWidth = size.width.toFloat() / buckets.size
                            val tapped = (offset.x / slotWidth).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectBucket(tapped)
                        }
                    },
        ) {
            val count = buckets.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.48f).coerceIn(14.dp.toPx(), 30.dp.toPx())
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
            val topPad = 6.dp.toPx()
            val usableHeight = size.height - topPad * 2f
            val progress = animProgress.value

            buckets.forEachIndexed { index, bucket ->
                val isSelected = index == safeSelected
                val alpha = if (isSelected) 1f else 0.28f
                val left = index * slotWidth + (slotWidth - barWidth) / 2f
                val totalForBar = max(bucket.purchasedVnd, bucket.consumedVnd + bucket.discardedVnd)

                // Soft capsule background track
                drawRoundRect(
                    color = ReportUiTokens.BarTrack.copy(alpha = if (isSelected) 1f else 0.65f),
                    topLeft = Offset(left, topPad),
                    size = Size(barWidth, usableHeight),
                    cornerRadius = corner,
                )

                if (totalForBar > 0L) {
                    val rawRatio = (totalForBar.toFloat() / maxTotal.toFloat()).coerceIn(0.14f, 1f)
                    val totalBarHeight = usableHeight * rawRatio * progress
                    val topY = topPad + (usableHeight - totalBarHeight)

                    val wasteRatio =
                        (bucket.discardedVnd.toFloat() / totalForBar.toFloat()).coerceIn(0f, 1f)
                    val wasteHeight = totalBarHeight * wasteRatio
                    val greenHeight = (totalBarHeight - wasteHeight).coerceAtLeast(0f)

                    // Subtle halo glow behind selected bar
                    if (isSelected && totalBarHeight > 2f) {
                        val glowPad = 3.dp.toPx()
                        drawRoundRect(
                            color = ReportUiTokens.BarConsumed.copy(alpha = 0.12f),
                            topLeft = Offset(left - glowPad, topY - glowPad),
                            size = Size(barWidth + glowPad * 2f, totalBarHeight + glowPad * 2f),
                            cornerRadius = CornerRadius((barWidth + glowPad * 2f) / 2f, (barWidth + glowPad * 2f) / 2f),
                        )
                    }

                    // Bottom green pill (consumed / usable share)
                    if (greenHeight > 0f) {
                        drawRoundRect(
                            color = ReportUiTokens.BarConsumed.copy(alpha = alpha),
                            topLeft = Offset(left, topY + wasteHeight),
                            size = Size(barWidth, greenHeight),
                            cornerRadius = corner,
                        )
                    }

                    // Top warm/red pill segment (discarded waste share)
                    if (wasteHeight > 0f) {
                        val wasteColor =
                            if (wasteRatio >= 0.25f) ReportUiTokens.BarWastedAlert else ReportUiTokens.BarWasted
                        val renderedWasteH =
                            wasteHeight.coerceAtLeast(barWidth * 0.55f).coerceAtMost(totalBarHeight)
                        drawRoundRect(
                            color = wasteColor.copy(alpha = alpha),
                            topLeft = Offset(left, topY),
                            size = Size(barWidth, renderedWasteH),
                            cornerRadius = corner,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        // Tappable axis labels row (48dp min height for accessibility)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            buckets.forEachIndexed { index, bucket ->
                val isSelected = index == safeSelected
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelectBucket(index) },
                            ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) ReportUiTokens.TextPrimary else ReportUiTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier =
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) ReportUiTokens.PrimaryGreen else Color.Transparent,
                                ),
                    )
                }
            }
        }
    }
}

/**
 * Interactive segmented Donut chart with rounded caps and angular gaps (Template 2 — Assets).
 * Supports direct touch hit-testing on individual slices to toggle selection.
 */
@Composable
internal fun CategoryDonutChart(
    slices: List<DonutSlice>,
    selectedCategoryName: String?,
    centerPrimaryText: String,
    centerSubtitle: String,
    centerPillText: String,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    onSelectCategory: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    val sliceSignature = remember(slices) { slices.joinToString("|") { "${it.category}:${it.weight}" } }
    val animProgress = remember { Animatable(if (skipAnimation) 1f else 0f) }

    LaunchedEffect(sliceSignature, skipAnimation) {
        if (skipAnimation) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        modifier =
            modifier
                .size(224.dp)
                .semantics { contentDescription = contentDescriptionText },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(14.dp)
                    .pointerInput(slices) {
                        detectTapGestures { offset ->
                            val totalWeight = slices.sumOf { it.weight.toDouble() }.toFloat()
                            if (slices.isEmpty() || totalWeight <= 0f) return@detectTapGestures

                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val ringRadius = minOf(size.width, size.height) / 2f
                            val hitBandHalf = 26.dp.toPx()

                            val dx = offset.x - centerX
                            val dy = offset.y - centerY
                            val dist = hypot(dx, dy)
                            if (dist < ringRadius - hitBandHalf || dist > ringRadius + hitBandHalf) {
                                return@detectTapGestures
                            }

                            val rawDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            val clockwiseFromTop = (rawDeg + 90f + 360f) % 360f

                            val gapDegrees = if (slices.size > 1) 6f else 0f
                            val availableDegrees = (360f - gapDegrees * slices.size).coerceAtLeast(180f)
                            var cursor = 0f
                            for (slice in slices) {
                                val sweep = (slice.weight / totalWeight) * availableDegrees
                                val slotEnd = cursor + sweep + gapDegrees
                                if (clockwiseFromTop >= cursor && clockwiseFromTop <= slotEnd) {
                                    onSelectCategory(slice.category)
                                    break
                                }
                                cursor = slotEnd
                            }
                        }
                    },
        ) {
            val baseStrokePx = 18.dp.toPx()
            val selectedStrokePx = 23.dp.toPx()
            val totalWeight = slices.sumOf { it.weight.toDouble() }.toFloat()

            if (slices.isEmpty() || totalWeight <= 0f) {
                drawArc(
                    color = ReportUiTokens.GaugeTrack,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = baseStrokePx, cap = StrokeCap.Round),
                )
                return@Canvas
            }

            val gapDegrees = if (slices.size > 1) 6f else 0f
            val availableDegrees = (360f - gapDegrees * slices.size).coerceAtLeast(180f)
            var startAngle = -90f
            val progress = animProgress.value

            slices.forEach { slice ->
                val rawSweep = (slice.weight / totalWeight) * availableDegrees
                val sweep = (rawSweep * progress).coerceAtLeast(if (progress > 0f) 2f else 0f)
                val isSelected = selectedCategoryName != null && slice.category == selectedCategoryName
                val isDimmed = selectedCategoryName != null && !isSelected
                val strokePx = if (isSelected) selectedStrokePx else baseStrokePx

                if (sweep > 0f) {
                    drawArc(
                        color = slice.color.copy(alpha = if (isDimmed) 0.30f else 1f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
                startAngle += rawSweep + gapDegrees
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 30.dp),
        ) {
            Text(
                text = centerPrimaryText,
                style =
                    MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                color = ReportUiTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = centerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ReportUiTokens.TextSecondary,
                maxLines = 1,
            )
            Surface(
                shape = CircleShape,
                color = ReportUiTokens.PillPositiveBg,
            ) {
                Text(
                    text = centerPillText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = ReportUiTokens.PillPositiveText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    maxLines = 1,
                )
            }
        }
    }
}
