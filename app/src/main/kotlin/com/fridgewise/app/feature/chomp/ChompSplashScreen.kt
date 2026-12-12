package com.fridgewise.app.feature.chomp

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewise.app.feature.chomp.illustrations.ChompKitchenChefIllustration
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PILL_MICRO_TILTS = floatArrayOf(-2.2f, 1.2f, -1.8f, 1.0f)

/** Route wrapper wiring platform status & navigation bar contrast for [ChompSplashScreen]. */
@Composable
fun ChompSplashRoute(
    isSessionReady: Boolean,
    onSplashComplete: () -> Unit,
    modifier: Modifier = Modifier,
    minDisplayMillis: Long = SPLASH_MIN_DISPLAY_MILLIS,
) {
    ChompSystemBarsEffect(lightStatusBars = true, lightNavigationBars = true)
    ChompSplashScreen(
        modifier = modifier,
        isSessionReady = isSessionReady,
        minDisplayMillis = minDisplayMillis,
        onSplashComplete = onSplashComplete,
    )
}

/**
 * Auto-splash screen for FridgeWise ("Cook smarter not harder").
 * Features a mint-cream vertical gradient canvas, animated kitchen & chef line-art illustration,
 * 4 micro-tilted pastel headline word-chips in Lexend (`DisplayFontFamily`), 2-line subtitle
 * in Be Vietnam Pro (`BodyFontFamily`), and dual-gated auto-advance (`minDisplayMillis` AND
 * `isSessionReady`).
 */
@Composable
fun ChompSplashScreen(
    modifier: Modifier = Modifier,
    isSessionReady: Boolean = true,
    minDisplayMillis: Long = SPLASH_MIN_DISPLAY_MILLIS,
    onSplashComplete: () -> Unit = {},
) {
    val colors = ChompColors.current
    val isInspection = LocalInspectionMode.current
    val currentOnSplashComplete by rememberUpdatedState(onSplashComplete)

    val kitchenProgress = remember(isInspection) { Animatable(if (isInspection) 1f else 0f) }
    val chefPopProgress = remember(isInspection) { Animatable(if (isInspection) 1f else 0f) }
    val pillProgress = remember(isInspection) { List(4) { Animatable(if (isInspection) 1f else 0f) } }
    val subtitleProgress = remember(isInspection) { Animatable(if (isInspection) 1f else 0f) }

    var minDurationElapsed by rememberSaveable { mutableStateOf(false) }
    var hasDispatchedComplete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(minDisplayMillis, isInspection) {
        if (isInspection) return@LaunchedEffect
        launch {
            kitchenProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(70L)
            chefPopProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            )
        }
        for (index in pillProgress.indices) {
            launch {
                delay(180L + index * 70L)
                pillProgress[index].animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                )
            }
        }
        launch {
            delay(460L)
            subtitleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
            )
        }
        if (!minDurationElapsed) {
            delay(minDisplayMillis.coerceAtLeast(0L))
            minDurationElapsed = true
        }
    }

    LaunchedEffect(minDurationElapsed, isSessionReady, hasDispatchedComplete, isInspection) {
        if (!isInspection && minDurationElapsed && isSessionReady && !hasDispatchedComplete) {
            hasDispatchedComplete = true
            currentOnSplashComplete()
        }
    }

    val whiskSwingProvider: () -> Float
    val herbSwayProvider: () -> Float
    val sparklePulseProvider: () -> Float
    if (isInspection) {
        whiskSwingProvider = { 0f }
        herbSwayProvider = { 0f }
        sparklePulseProvider = { 1f }
    } else {
        val idleTransition = rememberInfiniteTransition(label = "SplashKitchenIdle")
        val whiskSwingState =
            idleTransition.animateFloat(
                initialValue = -2.5f,
                targetValue = 2.5f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "WhiskSwing",
            )
        val herbSwayState =
            idleTransition.animateFloat(
                initialValue = -1.5f,
                targetValue = 1.5f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "HerbSway",
            )
        val sparklePulseState =
            idleTransition.animateFloat(
                initialValue = 0.88f,
                targetValue = 1.14f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "SparklePulse",
            )
        whiskSwingProvider = { whiskSwingState.value }
        herbSwayProvider = { herbSwayState.value }
        sparklePulseProvider = { sparklePulseState.value }
    }

    val backgroundBrush =
        remember(colors.splashBgTop, colors.splashBgBottom) {
            Brush.verticalGradient(colors = listOf(colors.splashBgTop, colors.splashBgBottom))
        }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(ChompTestTags.SPLASH_ROOT)
                .drawBehind { drawRect(brush = backgroundBrush) },
    ) {
        val metrics = ChompViewportMetrics.from(widthDp = maxWidth.value, heightDp = maxHeight.value)
        val isCompactHeight = maxHeight < 620.dp
        val scrollModifier =
            if (isCompactHeight) {
                Modifier.verticalScroll(rememberScrollState())
            } else {
                Modifier
            }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .then(scrollModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else metrics.u(16f)))
            val artworkSizeModifier =
                if (isCompactHeight) {
                    Modifier.fillMaxWidth().height(216.dp)
                } else {
                    Modifier.weight(1f).fillMaxWidth()
                }
            ChompKitchenChefIllustration(
                palette = colors,
                chefPopProgressProvider = { chefPopProgress.value },
                whiskSwingDegreesProvider = whiskSwingProvider,
                sparklePulseProvider = sparklePulseProvider,
                herbSwayDegreesProvider = herbSwayProvider,
                contentDescription = ChompCopy.CD_CHEF_ILLUSTRATION,
                modifier =
                    artworkSizeModifier
                        .padding(horizontal = 4.dp)
                        .testTag(ChompTestTags.SPLASH_ARTWORK)
                        .graphicsLayer {
                            val p = kitchenProgress.value
                            alpha = p.coerceIn(0f, 1f)
                            val scale = 0.94f + 0.06f * p
                            scaleX = scale
                            scaleY = scale
                        },
            )
            Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else metrics.u(12f)))
            SplashHeadlinePillRow(
                colors = colors,
                metrics = metrics,
                pillProgress = pillProgress,
            )
            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else metrics.u(14f)))
            SplashSubtitle(
                colors = colors,
                metrics = metrics,
                subtitleProgressProvider = { subtitleProgress.value },
            )
            Spacer(modifier = Modifier.height(if (isCompactHeight) 18.dp else metrics.u(32f)))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SplashHeadlinePillRow(
    colors: ChompColorPalette,
    metrics: ChompViewportMetrics,
    pillProgress: List<Animatable<Float, *>>,
) {
    val words = ChompCopy.SPLASH_HEADLINE_PILLS
    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .testTag(ChompTestTags.SPLASH_PILLS_ROW),
        horizontalArrangement = Arrangement.spacedBy((-2).dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in words.indices) {
            val (bg, fg) =
                when (index) {
                    0 -> colors.pill1Bg to colors.pill1Text
                    1 -> colors.pill2Bg to colors.pill2Text
                    2 -> colors.pill3Bg to colors.pill3Text
                    else -> colors.pill4Bg to colors.pill4Text
                }
            val progress = pillProgress[index]
            SplashHeadlinePill(
                text = words[index],
                backgroundColor = bg,
                textColor = fg,
                tiltDegrees = PILL_MICRO_TILTS[index],
                metrics = metrics,
                progressProvider = { progress.value },
            )
        }
    }
}

@Composable
private fun SplashHeadlinePill(
    text: String,
    backgroundColor: Color,
    textColor: Color,
    tiltDegrees: Float,
    metrics: ChompViewportMetrics,
    progressProvider: () -> Float,
) {
    Box(
        modifier =
            Modifier
                .graphicsLayer {
                    val p = progressProvider()
                    alpha = p.coerceIn(0f, 1f)
                    val s = 0.85f + 0.15f * p
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * 14f
                    rotationZ = tiltDegrees
                }.clip(CircleShape)
                .background(color = backgroundColor, shape = CircleShape)
                .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style =
                TextStyle(
                    color = textColor,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = metrics.sp(22f),
                    letterSpacing = (-0.3).sp,
                ),
            maxLines = 1,
        )
    }
}

@Composable
private fun SplashSubtitle(
    colors: ChompColorPalette,
    metrics: ChompViewportMetrics,
    subtitleProgressProvider: () -> Float,
) {
    Text(
        text = ChompCopy.SPLASH_SUBTITLE,
        style =
            TextStyle(
                color = colors.subtitleInk,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = metrics.sp(14.5f),
                lineHeight = metrics.sp(20f),
                textAlign = TextAlign.Center,
            ),
        maxLines = 2,
        modifier =
            Modifier
                .padding(horizontal = 24.dp)
                .testTag(ChompTestTags.SPLASH_SUBTITLE)
                .graphicsLayer {
                    val p = subtitleProgressProvider()
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 16.dp.toPx()
                },
    )
}

@Preview(name = "Splash Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ChompSplashScreenPreview() {
    FridgeWiseTheme {
        ChompSplashScreen()
    }
}
