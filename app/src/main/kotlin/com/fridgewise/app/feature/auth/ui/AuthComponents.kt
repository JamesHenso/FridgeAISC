package com.fridgewise.app.feature.auth.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fridgewise.app.R
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun AuthSplitTitle(
    firstPart: String,
    secondPart: String,
    modifier: Modifier = Modifier,
) {
    val colors = AuthColors.current
    val title =
        remember(firstPart, secondPart, colors.brandGreen, colors.textPrimary) {
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.brandGreen, fontWeight = FontWeight.Bold)) {
                    append(firstPart)
                }
                withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.Bold)) {
                    append(secondPart)
                }
            }
        }
    Text(
        text = title,
        fontFamily = DisplayFontFamily,
        fontSize = AuthMetrics.titleFontSize,
        textAlign = TextAlign.Center,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun AuthSubtitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = AuthColors.current
    Text(
        text = text,
        color = colors.textSecondary,
        fontSize = AuthMetrics.subtitleFontSize,
        lineHeight = AuthMetrics.subtitleLineHeight,
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = modifier,
    )
}

@Composable
fun AuthUnderlineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: String? = null,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    testTag: String? = null,
    passwordToggleTestTag: String? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
    bringIntoViewBottomClearance: Dp = AuthMetrics.textFieldBringIntoViewClearance,
) {
    val colors = AuthColors.current
    val isInspection = LocalInspectionMode.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val localBringIntoView = remember { BringIntoViewRequester() }
    val activeBringIntoView = bringIntoViewRequester ?: localBringIntoView
    var isFocused by remember { mutableStateOf(false) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    val bottomClearancePx = with(density) { bringIntoViewBottomClearance.toPx() }
    val imeBottomPx = WindowInsets.ime.getBottom(density)

    val underlineFractionState =
        animateFloatAsState(
            targetValue = if (isFocused || error != null) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "underlineFraction",
        )
    val activeUnderlineColor = if (error != null) colors.errorRed else colors.brandGreen
    val inactiveUnderlineColor = colors.underlineInactive

    val shakeOffsetPx = remember { Animatable(0f) }
    val maxShakePx = with(density) { 8.dp.toPx() }
    LaunchedEffect(error, isInspection) {
        if (error != null && !isInspection) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            shakeOffsetPx.snapTo(0f)
            shakeOffsetPx.animateTo(
                targetValue = 0f,
                animationSpec =
                    keyframes {
                        durationMillis = 300
                        -maxShakePx at 50
                        maxShakePx at 100
                        -maxShakePx * 0.7f at 150
                        maxShakePx * 0.7f at 200
                        -maxShakePx * 0.3f at 250
                        0f at 300
                    },
            )
        } else {
            shakeOffsetPx.snapTo(0f)
        }
    }

    LaunchedEffect(isFocused, imeBottomPx, isInspection) {
        if (isFocused && !isInspection) {
            delay(150)
            val targetRect =
                if (fieldSize.width > 0 && fieldSize.height > 0) {
                    Rect(
                        left = 0f,
                        top = 0f,
                        right = fieldSize.width.toFloat(),
                        bottom = fieldSize.height.toFloat() + bottomClearancePx,
                    )
                } else {
                    null
                }
            activeBringIntoView.bringIntoView(targetRect)
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .onSizeChanged { fieldSize = it }
                .bringIntoViewRequester(activeBringIntoView)
                .offset { IntOffset(shakeOffsetPx.value.roundToInt(), 0) },
    ) {
        Text(
            text = label,
            fontSize = AuthMetrics.fieldLabelFontSize,
            color = if (error != null) colors.errorRed else colors.textSecondary,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fieldModifier =
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 32.dp)
                    .onFocusChanged { isFocused = it.isFocused }
                    .let { base -> if (testTag != null) base.testTag(testTag) else base }
                    .semantics {
                        contentDescription = label
                        if (error != null) error(error)
                    }

            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle =
                    TextStyle(
                        fontFamily = BodyFontFamily,
                        fontSize = AuthMetrics.fieldTextFontSize,
                        color = if (enabled) colors.textPrimary else colors.textSecondary,
                        fontWeight = FontWeight.Normal,
                    ),
                cursorBrush = SolidColor(if (error != null) colors.errorRed else colors.brandGreen),
                visualTransformation =
                    if (isPassword && !passwordVisible) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = imeAction,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onNext = { onImeAction() },
                        onDone = { onImeAction() },
                        onSend = { onImeAction() },
                    ),
                modifier = fieldModifier,
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                fontSize = AuthMetrics.fieldTextFontSize,
                                color = colors.textSecondary.copy(alpha = 0.55f),
                                maxLines = 1,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            if (isPassword && onTogglePasswordVisibility != null) {
                val toggleCd =
                    stringResource(
                        if (passwordVisible) R.string.auth_password_hide else R.string.auth_password_show,
                    )
                val toggleModifier =
                    Modifier
                        .size(AuthMetrics.minTouchTarget)
                        .clip(CircleShape)
                        .clickable(
                            enabled = enabled,
                            role = Role.Button,
                            onClick = onTogglePasswordVisibility,
                        ).let { base ->
                            if (passwordToggleTestTag != null) base.testTag(passwordToggleTestTag) else base
                        }.semantics { contentDescription = toggleCd }

                Box(
                    modifier = toggleModifier,
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    AnimatedContent(
                        targetState = passwordVisible,
                        transitionSpec = {
                            (fadeIn(tween(180)) togetherWith fadeOut(tween(180)))
                        },
                        label = "eyeIconToggle",
                    ) { visible ->
                        Icon(
                            painter =
                                painterResource(
                                    if (visible) R.drawable.ic_eye_on else R.drawable.ic_eye_off,
                                ),
                            contentDescription = null,
                            tint = colors.eyeIconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .drawBehind {
                        val baseStroke = 1.dp.toPx()
                        val baseY = size.height - baseStroke / 2f
                        drawLine(
                            color = inactiveUnderlineColor,
                            start = Offset(0f, baseY),
                            end = Offset(size.width, baseY),
                            strokeWidth = baseStroke,
                        )
                        val fraction = underlineFractionState.value
                        if (fraction > 0f) {
                            val halfWidth = (size.width / 2f) * fraction
                            val centerX = size.width / 2f
                            val activeStroke = 2.dp.toPx()
                            val activeY = size.height - activeStroke / 2f
                            drawLine(
                                color = activeUnderlineColor,
                                start = Offset(centerX - halfWidth, activeY),
                                end = Offset(centerX + halfWidth, activeY),
                                strokeWidth = activeStroke,
                            )
                        }
                    },
        )

        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(tween(160)) + expandVertically(),
            exit = fadeOut(tween(120)) + shrinkVertically(),
        ) {
            Text(
                text = error.orEmpty(),
                color = colors.errorRed,
                fontSize = AuthMetrics.errorFontSize,
                modifier = Modifier.padding(top = 5.dp),
            )
        }
    }
}

@Composable
fun AuthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
    progressTestTag: String? = null,
) {
    val colors = AuthColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState =
        animateFloatAsState(
            targetValue = if (isPressed && enabled && !isLoading) 0.97f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "primaryButtonScale",
        )
    val containerColor by animateColorAsState(
        targetValue =
            when {
                !enabled && !isLoading -> colors.brandGreenContainer.copy(alpha = 0.45f)
                isPressed && !isLoading -> colors.brandGreenPressed
                else -> colors.brandGreenContainer
            },
        animationSpec = tween(120),
        label = "primaryButtonColor",
    )

    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = AuthShapes.button,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = colors.onBrandGreen,
                disabledContainerColor = containerColor,
                disabledContentColor = colors.onBrandGreen,
            ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .height(AuthMetrics.buttonHeight)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }.let { base -> if (testTag != null) base.testTag(testTag) else base }
                .semantics { if (isLoading) disabled() },
    ) {
        AnimatedContent(
            targetState = isLoading,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
            label = "primaryButtonContent",
        ) { loading ->
            if (loading) {
                CircularProgressIndicator(
                    modifier =
                        Modifier
                            .size(20.dp)
                            .let { base -> if (progressTestTag != null) base.testTag(progressTestTag) else base },
                    strokeWidth = 2.dp,
                    color = colors.onBrandGreen,
                )
            } else {
                Text(
                    text = text,
                    fontSize = AuthMetrics.primaryButtonFontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun AuthGoogleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    val colors = AuthColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState =
        animateFloatAsState(
            targetValue = if (isPressed && enabled && !isLoading) 0.97f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "googleButtonScale",
        )
    val containerColor by animateColorAsState(
        targetValue = if (isPressed && !isLoading) colors.googleButtonPressed else colors.googleButtonBg,
        animationSpec = tween(120),
        label = "googleButtonColor",
    )

    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = AuthShapes.button,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = colors.textPrimary,
                disabledContainerColor = containerColor,
                disabledContentColor = colors.textSecondary,
            ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .height(AuthMetrics.buttonHeight)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }.let { base -> if (testTag != null) base.testTag(testTag) else base },
    ) {
        AnimatedContent(
            targetState = isLoading,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
            label = "googleButtonContent",
        ) { loading ->
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.textPrimary,
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_google_g),
                        contentDescription = null,
                        modifier = Modifier.size(AuthMetrics.googleIconSize),
                    )
                    Spacer(Modifier.width(AuthMetrics.googleIconGap))
                    Text(
                        text = text,
                        fontSize = AuthMetrics.googleButtonFontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun AuthCurvedWaveHeader(
    height: Dp,
    leftFraction: Float,
    troughFraction: Float,
    rightFraction: Float,
    modifier: Modifier = Modifier,
    heightProvider: (() -> Dp)? = null,
    rightFractionProvider: (() -> Float)? = null,
    content: @Composable BoxScope.(idleFloatModifier: Modifier) -> Unit,
) {
    val colors = AuthColors.current
    val isInspection = LocalInspectionMode.current
    val density = LocalDensity.current

    val revealProgress = remember { Animatable(if (isInspection) 1f else 0f) }
    LaunchedEffect(isInspection) {
        if (!isInspection) {
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            )
        }
    }

    val idleFloatPx: () -> Float =
        if (isInspection) {
            { 0f }
        } else {
            val transition = rememberInfiniteTransition(label = "authHeaderFloat")
            val floatDpState =
                transition.animateFloat(
                    initialValue = -4f,
                    targetValue = 4f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "authHeaderFloatDp",
                )
            val densityPx = density.density
            ({ floatDpState.value * densityPx })
        }

    val waveColor = colors.brandGreenContainer
    val waveElevationOffsetPx = with(density) { 18.dp.toPx() }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val targetHeightPx = (heightProvider?.invoke() ?: height).roundToPx().coerceAtLeast(0)
                    val placeable =
                        measurable.measure(
                            constraints.copy(minHeight = targetHeightPx, maxHeight = targetHeightPx),
                        )
                    layout(placeable.width, targetHeightPx) {
                        placeable.place(0, 0)
                    }
                }.clipToBounds()
                .graphicsLayer {
                    val p = revealProgress.value
                    translationY = -waveElevationOffsetPx * (1f - p)
                    alpha = p
                }.drawWithCache {
                    val w = size.width
                    val h = size.height
                    val effectiveRightFraction = rightFractionProvider?.invoke() ?: rightFraction
                    val leftY = h * leftFraction
                    val troughY = h * troughFraction
                    val rightY = h * effectiveRightFraction
                    val troughX = w * 0.36f
                    val path =
                        Path().apply {
                            moveTo(0f, 0f)
                            lineTo(0f, leftY)
                            cubicTo(
                                w * 0.14f,
                                leftY + (troughY - leftY) * 0.45f,
                                w * 0.24f,
                                troughY,
                                troughX,
                                troughY,
                            )
                            cubicTo(
                                w * 0.56f,
                                troughY,
                                w * 0.80f,
                                rightY + (troughY - rightY) * 0.35f,
                                w,
                                rightY,
                            )
                            lineTo(w, 0f)
                            close()
                        }
                    onDrawBehind {
                        drawPath(path = path, color = waveColor)
                    }
                },
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .statusBarsPadding(),
        ) {
            content(Modifier.graphicsLayer { translationY = idleFloatPx() })
        }
    }
}

@Composable
fun AuthInlineErrorBanner(
    message: String,
    testTag: String,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = AuthColors.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(AuthShapes.banner)
                .background(colors.errorRed.copy(alpha = 0.10f))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag(testTag)
                .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = colors.errorRed,
            fontSize = AuthMetrics.errorFontSize,
            modifier = Modifier.weight(1f),
        )
        if (dismissLabel != null && onDismiss != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = dismissLabel,
                color = colors.errorRed,
                fontSize = AuthMetrics.errorFontSize,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun AuthFooterLinkRow(
    prefixText: String,
    actionText: String,
    onActionClick: () -> Unit,
    enabled: Boolean,
    actionTestTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = AuthColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = prefixText,
            color = colors.textSecondary,
            fontSize = AuthMetrics.linkFontSize,
        )
        Box(
            modifier =
                Modifier
                    .defaultMinSize(minHeight = AuthMetrics.minTouchTarget)
                    .clip(AuthShapes.button)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onActionClick)
                    .padding(horizontal = 4.dp)
                    .testTag(actionTestTag),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionText,
                color = colors.brandGreen,
                fontSize = AuthMetrics.linkFontSize,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
