package com.fridgewise.app.feature.profile.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.feature.auth.ui.AuthCurvedWaveHeader
import com.fridgewise.app.feature.auth.ui.AuthMetrics
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.feature.profile.domain.avatarInitials
import com.fridgewise.app.ui.theme.DisplayFontFamily

val PROFILE_WAVE_LEFT_FRACTION = 43f / 48f
val PROFILE_WAVE_RIGHT_FRACTION = 34f / 48f
val PROFILE_WAVE_HEADER_HEIGHT = 200.dp

/**
 * Screen frame with the green [AuthCurvedWaveHeader] under the status bar:
 * white back chevron drawn over the wave, scrollable content at 16dp horizontal
 * padding, optional pinned [bottomBar]. [waveContent] receives the header's
 * idle-float modifier so its hero can float with the auth screens' animation.
 */
@Composable
fun ProfileWaveScaffold(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    waveHeight: Dp = PROFILE_WAVE_HEADER_HEIGHT,
    waveHeightProvider: (() -> Dp)? = null,
    onWaveCoversStatusBarChange: (Boolean) -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    waveContent: @Composable BoxScope.(idleFloatModifier: Modifier) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)

    val waveCoversStatusBar by remember(statusBarTopPx) {
        derivedStateOf {
            if (statusBarTopPx <= 0) {
                true
            } else {
                val currentHeaderPx =
                    with(density) { (waveHeightProvider?.invoke() ?: waveHeight).toPx() }
                (currentHeaderPx * PROFILE_WAVE_RIGHT_FRACTION - scrollState.value) >= statusBarTopPx
            }
        }
    }
    LaunchedEffect(waveCoversStatusBar) {
        onWaveCoversStatusBarChange(waveCoversStatusBar)
    }

    val backIconBottomPx = with(density) { (4.dp + AuthMetrics.minTouchTarget * 0.65f).toPx() }
    val waveCoversBackButton by remember(statusBarTopPx, backIconBottomPx) {
        derivedStateOf {
            val currentHeaderPx =
                with(density) { (waveHeightProvider?.invoke() ?: waveHeight).toPx() }
            (currentHeaderPx * PROFILE_WAVE_LEFT_FRACTION - scrollState.value) >=
                (statusBarTopPx + backIconBottomPx)
        }
    }
    val backIconTint by animateColorAsState(
        targetValue = if (waveCoversBackButton) Color.White else ProfileUiTokens.Ink,
        animationSpec = tween(durationMillis = 150),
        label = "profileBackIconTint",
    )

    Box(modifier = modifier.fillMaxSize().background(ProfileUiTokens.Canvas)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .then(if (bottomBar == null) Modifier.navigationBarsPadding().imePadding() else Modifier),
            ) {
                AuthCurvedWaveHeader(
                    height = waveHeight,
                    leftFraction = PROFILE_WAVE_LEFT_FRACTION,
                    troughFraction = 1.0f,
                    rightFraction = PROFILE_WAVE_RIGHT_FRACTION,
                    heightProvider = waveHeightProvider,
                ) { idleFloatModifier ->
                    waveContent(idleFloatModifier)
                }
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    content()
                }
            }
            if (bottomBar != null) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    bottomBar()
                }
            }
        }
        IconButton(
            onClick = onBack,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 8.dp, top = 4.dp)
                    .size(AuthMetrics.minTouchTarget),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.account_cd_back),
                tint = backIconTint,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** White card: radius 16dp, 1dp border, no elevation. Content supplies its own padding. */
@Composable
fun ProfileCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        color = ProfileUiTokens.Card,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, ProfileUiTokens.CardBorder),
        modifier = modifier.fillMaxWidth(),
        content = { Column(content = content) },
    )
}

@Composable
fun ProfileSectionHeader(title: String) {
    Text(
        text = title,
        style = ProfileTypography.SectionHeader,
        modifier = Modifier.padding(start = 2.dp, top = 24.dp, bottom = 12.dp),
    )
}

/** 56dp+ list row as its own bordered card: leading icon, title + optional desc, chevron. */
@Composable
fun ProfileListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    desc: String? = null,
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    danger: Boolean = false,
    testTag: String? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    val accent = if (danger) ProfileUiTokens.Danger else ProfileUiTokens.Accent
    Surface(
        onClick = onClick,
        color = ProfileUiTokens.Card,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, ProfileUiTokens.CardBorder),
        modifier = modifier.fillMaxWidth().let { m -> if (testTag != null) m.testTag(testTag) else m },
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                icon != null -> {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }

                iconRes != null -> {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = ProfileTypography.RowTitle,
                    color = if (danger) ProfileUiTokens.Danger else ProfileUiTokens.Ink,
                )
                if (desc != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = desc,
                        style = ProfileTypography.RowDesc,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!danger) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = ProfileUiTokens.Faint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Circular avatar (D7): image when [avatarUrl] loads, initials otherwise —
 * also while loading and on error, so the user never sees a blank/grey dot.
 */
@Composable
fun UserAvatar(
    name: String,
    email: String,
    avatarUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val initials = remember(name, email) { avatarInitials(name, email) }
    val circleModifier =
        modifier
            .size(size)
            .clip(CircleShape)
            .background(FridgeUiTokens.MintSurface)

    if (avatarUrl.isNullOrBlank()) {
        InitialsCircle(initials = initials, size = size, modifier = circleModifier)
    } else {
        SubcomposeAsyncImage(
            model = avatarUrl,
            contentDescription = stringResource(R.string.account_cd_avatar),
            contentScale = ContentScale.Crop,
            modifier = circleModifier,
            loading = { InitialsCircle(initials = initials, size = size) },
            error = { InitialsCircle(initials = initials, size = size) },
        )
    }
}

/** 88dp [UserAvatar] inside a 3dp white ring, for the wave header hero. */
@Composable
fun ProfileWaveAvatar(
    name: String,
    email: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(94.dp).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        UserAvatar(name = name, email = email, avatarUrl = avatarUrl, size = 88.dp)
    }
}

@Composable
private fun InitialsCircle(
    initials: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(FridgeUiTokens.MintSurface),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            fontFamily = DisplayFontFamily,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            fontSize = (size.value * 0.38f).sp,
            color = FridgeUiTokens.EmeraldDeep,
            maxLines = 1,
        )
    }
}

/**
 * Shared form field: white, 1dp FieldBorder, radius 12dp, height 52dp, leading icon 20dp,
 * optional trailing slot. Focused → Accent 1.5dp border; error → Danger 1dp border;
 * read-only → FieldBg fill with Sub text.
 */
@Composable
fun ProfileTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    readOnlyStyle: Boolean = false,
    leadingIcon: ImageVector? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
    testTag: String? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    val containerColor = if (readOnlyStyle) ProfileUiTokens.FieldBg else ProfileUiTokens.Card
    val borderColor =
        when {
            isError -> ProfileUiTokens.Danger
            focused && !readOnlyStyle -> ProfileUiTokens.Accent
            else -> ProfileUiTokens.FieldBorder
        }
    val borderWidth = if (focused && !isError && !readOnlyStyle) 1.5.dp else 1.dp
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        textStyle =
            ProfileTypography.FieldText.copy(
                color = if (readOnlyStyle) ProfileUiTokens.Sub else ProfileUiTokens.Ink,
            ),
        modifier =
            modifier
                .fillMaxWidth()
                .height(52.dp)
                .onFocusChanged { focused = it.isFocused }
                .let { m -> if (testTag != null) m.testTag(testTag) else m },
        decorationBox = { innerTextField ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(containerColor)
                        .border(borderWidth, borderColor, shape)
                        .padding(horizontal = 16.dp),
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = ProfileUiTokens.Sub,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Box(modifier = Modifier.weight(1f)) { innerTextField() }
                if (trailing != null) {
                    Spacer(Modifier.width(8.dp))
                    trailing()
                }
            }
        },
    )
}

@Composable
fun ProfilePillButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = ProfileUiTokens.Accent,
                contentColor = Color.White,
                disabledContainerColor = ProfileUiTokens.Accent.copy(alpha = 0.35f),
                disabledContentColor = Color.White,
            ),
        modifier =
            modifier
                .fillMaxWidth()
                .height(52.dp)
                .let { m -> if (testTag != null) m.testTag(testTag) else m },
    ) {
        Text(text = label, style = ProfileTypography.Button)
    }
}
