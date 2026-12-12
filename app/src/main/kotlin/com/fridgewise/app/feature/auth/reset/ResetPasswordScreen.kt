package com.fridgewise.app.feature.auth.reset

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.auth.ui.AuthColors
import com.fridgewise.app.feature.auth.ui.AuthCurvedWaveHeader
import com.fridgewise.app.feature.auth.ui.AuthInlineErrorBanner
import com.fridgewise.app.feature.auth.ui.AuthMetrics
import com.fridgewise.app.feature.auth.ui.AuthPrimaryButton
import com.fridgewise.app.feature.auth.ui.AuthSplitTitle
import com.fridgewise.app.feature.auth.ui.AuthSubtitle
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.feature.auth.ui.AuthUnderlineTextField
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme

@Composable
fun ResetPasswordRoute(
    email: String,
    attemptId: Long,
    onPasswordUpdated: () -> Unit,
    onCancelRecovery: () -> Unit,
    modifier: Modifier = Modifier,
    isCancelling: Boolean = false,
    externalErrorMessage: UiText? = null,
    onClearExternalError: () -> Unit = {},
    viewModel: ResetPasswordViewModel = hiltViewModel(),
) {
    var waveCoversStatusBar by remember { mutableStateOf(true) }
    ChompSystemBarsEffect(
        lightStatusBars = !waveCoversStatusBar,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )

    LaunchedEffect(attemptId) {
        viewModel.beginAttempt(attemptId)
    }

    val context = LocalContext.current
    DisposableEffect(attemptId) {
        onDispose {
            val isChangingConfig = (context as? Activity)?.isChangingConfigurations == true
            if (!isChangingConfig) {
                viewModel.reset(expectedAttemptId = attemptId)
            }
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(enabled = !state.isSubmitting && !isCancelling) {
        if (state.isSuccess) {
            onPasswordUpdated()
        } else {
            onCancelRecovery()
        }
    }

    ResetPasswordScreen(
        email = email,
        state = state,
        isCancelling = isCancelling,
        externalErrorMessage = externalErrorMessage,
        onPasswordChange = {
            onClearExternalError()
            viewModel.onPasswordChange(it)
        },
        onConfirmPasswordChange = {
            onClearExternalError()
            viewModel.onConfirmPasswordChange(it)
        },
        onTogglePasswordVisibility = viewModel::onTogglePasswordVisibility,
        onToggleConfirmPasswordVisibility = viewModel::onToggleConfirmPasswordVisibility,
        onSubmit = {
            onClearExternalError()
            viewModel.onSubmit()
        },
        onContinueClick = onPasswordUpdated,
        onBackClick = {
            if (state.isSuccess) {
                onPasswordUpdated()
            } else {
                onCancelRecovery()
            }
        },
        onWaveCoversStatusBarChange = { waveCoversStatusBar = it },
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResetPasswordScreen(
    email: String,
    state: ResetPasswordUiState,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    onContinueClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCancelling: Boolean = false,
    externalErrorMessage: UiText? = null,
    onWaveCoversStatusBarChange: (Boolean) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
) {
    val colors = AuthColors.current
    val focusManager = LocalFocusManager.current
    val isInspection = LocalInspectionMode.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = !isInspection && (WindowInsets.isImeVisible || imeBottomPx > 0)
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val statusBarTopDp = with(density) { statusBarTopPx.toDp() }
    val bannerMessage = state.errorMessage ?: externalErrorMessage
    val isBusy = state.isSubmitting || isCancelling

    val headerHeightState =
        animateDpAsState(
            targetValue =
                if (isImeVisible) {
                    statusBarTopDp + AuthMetrics.forgotImeWaveExtraHeight
                } else {
                    RESET_WAVE_HEADER_HEIGHT
                },
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "resetWaveHeaderHeight",
        )
    val illustrationFactorState =
        animateFloatAsState(
            targetValue = if (isImeVisible) 0f else 1f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "resetIllustrationFactor",
        )

    val waveCoversStatusBar by remember(statusBarTopPx) {
        derivedStateOf {
            if (statusBarTopPx <= 0) {
                true
            } else {
                val currentHeaderPx = with(density) { headerHeightState.value.toPx() }
                val waveRightBottomPx = currentHeaderPx * RESET_WAVE_RIGHT_FRACTION
                (waveRightBottomPx - scrollState.value) >= statusBarTopPx
            }
        }
    }
    LaunchedEffect(waveCoversStatusBar) {
        onWaveCoversStatusBarChange(waveCoversStatusBar)
    }

    val backIconBottomPx = with(density) { (4.dp + AuthMetrics.minTouchTarget * 0.65f).toPx() }
    val waveCoversBackButton by remember(statusBarTopPx, backIconBottomPx) {
        derivedStateOf {
            val currentHeaderPx = with(density) { headerHeightState.value.toPx() }
            val waveLeftBottomPx = currentHeaderPx * RESET_WAVE_LEFT_FRACTION
            (waveLeftBottomPx - scrollState.value) >= (statusBarTopPx + backIconBottomPx)
        }
    }
    val backIconTint by animateColorAsState(
        targetValue = if (waveCoversBackButton) colors.onBrandGreen else colors.textPrimary,
        animationSpec = tween(durationMillis = 150),
        label = "resetBackIconTint",
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .imePadding(),
            ) {
                AuthCurvedWaveHeader(
                    height = RESET_WAVE_HEADER_HEIGHT,
                    leftFraction = RESET_WAVE_LEFT_FRACTION,
                    troughFraction = 1.0f,
                    rightFraction = RESET_WAVE_RIGHT_FRACTION,
                    heightProvider = { headerHeightState.value },
                ) { idleFloatModifier ->
                    Image(
                        painter = painterResource(R.drawable.illu_auth_forgot_password),
                        contentDescription = stringResource(R.string.cd_auth_forgot_illustration),
                        contentScale = ContentScale.Fit,
                        modifier =
                            idleFloatModifier
                                .align(Alignment.BottomCenter)
                                .padding(start = 24.dp, end = 24.dp, bottom = 14.dp)
                                .fillMaxWidth()
                                .height(RESET_ILLUSTRATION_HEIGHT)
                                .graphicsLayer {
                                    val factor = illustrationFactorState.value
                                    alpha = factor
                                    val s = 0.72f + 0.28f * factor
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                },
                    )
                }

                AnimatedContent(
                    targetState = state.isSuccess,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 16 }) togetherWith
                            fadeOut(tween(180))
                    },
                    label = "resetPasswordBody",
                ) { succeeded ->
                    if (!succeeded) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AuthMetrics.horizontalPadding),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier.height(16.dp))
                            AuthSplitTitle(
                                firstPart = stringResource(R.string.auth_reset_title_first),
                                secondPart = stringResource(R.string.auth_reset_title_second),
                            )
                            Spacer(Modifier.height(8.dp))
                            AuthSubtitle(
                                text =
                                    if (email.isNotBlank()) {
                                        stringResource(R.string.auth_reset_subtitle_with_email, email)
                                    } else {
                                        stringResource(R.string.auth_reset_subtitle)
                                    },
                            )
                            Spacer(Modifier.height(24.dp))

                            AuthUnderlineTextField(
                                value = state.password,
                                onValueChange = onPasswordChange,
                                label = stringResource(R.string.auth_reset_new_password),
                                placeholder = stringResource(R.string.auth_password_placeholder),
                                error = state.passwordError?.asString(),
                                enabled = !isBusy,
                                isPassword = true,
                                passwordVisible = state.isPasswordVisible,
                                onTogglePasswordVisibility = onTogglePasswordVisibility,
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                                onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                                testTag = AuthTestTags.RESET_PASSWORD,
                                passwordToggleTestTag = AuthTestTags.RESET_PASSWORD_TOGGLE,
                            )

                            Spacer(Modifier.height(16.dp))

                            AuthUnderlineTextField(
                                value = state.confirmPassword,
                                onValueChange = onConfirmPasswordChange,
                                label = stringResource(R.string.auth_reset_confirm_password),
                                placeholder = stringResource(R.string.auth_password_placeholder),
                                error = state.confirmPasswordError?.asString(),
                                enabled = !isBusy,
                                isPassword = true,
                                passwordVisible = state.isConfirmPasswordVisible,
                                onTogglePasswordVisibility = onToggleConfirmPasswordVisibility,
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                                onImeAction = {
                                    focusManager.clearFocus()
                                    if (!isBusy) onSubmit()
                                },
                                testTag = AuthTestTags.RESET_CONFIRM_PASSWORD,
                                passwordToggleTestTag = AuthTestTags.RESET_CONFIRM_PASSWORD_TOGGLE,
                                bringIntoViewBottomClearance = AuthMetrics.authButtonBringIntoViewClearance,
                            )

                            AnimatedVisibility(
                                visible = bannerMessage != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                AuthInlineErrorBanner(
                                    message = bannerMessage?.asString().orEmpty(),
                                    testTag = AuthTestTags.RESET_ERROR_BANNER,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }

                            Spacer(Modifier.height(24.dp))

                            AuthPrimaryButton(
                                text = stringResource(R.string.auth_reset_save_password),
                                onClick = {
                                    focusManager.clearFocus()
                                    onSubmit()
                                },
                                isLoading = state.isSubmitting,
                                enabled = !isBusy,
                                testTag = AuthTestTags.RESET_SUBMIT,
                            )

                            Spacer(Modifier.height(24.dp))
                        }
                    } else {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AuthMetrics.horizontalPadding),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier.height(20.dp))
                            Box(
                                modifier =
                                    Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(colors.successBadgeBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.brandGreen,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.auth_reset_success_title),
                                fontFamily = DisplayFontFamily,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag(AuthTestTags.RESET_SUCCESS_TITLE),
                            )
                            Spacer(Modifier.height(8.dp))
                            AuthSubtitle(text = stringResource(R.string.auth_reset_success_message))
                            Spacer(Modifier.height(24.dp))
                            AuthPrimaryButton(
                                text = stringResource(R.string.auth_reset_continue),
                                onClick = onContinueClick,
                                testTag = AuthTestTags.RESET_CONTINUE,
                            )
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }

            IconButton(
                onClick = onBackClick,
                enabled = !isBusy,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = 4.dp)
                        .size(AuthMetrics.minTouchTarget)
                        .testTag(AuthTestTags.RESET_BACK),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.auth_forgot_back_cd),
                    tint = backIconTint,
                )
            }
        }
    }
}

private val RESET_WAVE_HEADER_HEIGHT = 276.dp
private val RESET_ILLUSTRATION_HEIGHT = 188.dp
private const val RESET_WAVE_LEFT_FRACTION = 43f / 48f
private const val RESET_WAVE_RIGHT_FRACTION = 34f / 48f

@Preview(name = "Reset Password Form Light", showBackground = true, widthDp = 384, heightDp = 853)
@Composable
private fun ResetPasswordFormPreview() {
    FridgeWiseTheme {
        ResetPasswordScreen(
            email = "chef@fridgewise.app",
            state = ResetPasswordUiState(),
            onPasswordChange = {},
            onConfirmPasswordChange = {},
            onTogglePasswordVisibility = {},
            onToggleConfirmPasswordVisibility = {},
            onSubmit = {},
            onContinueClick = {},
            onBackClick = {},
        )
    }
}
