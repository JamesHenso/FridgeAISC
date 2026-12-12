package com.fridgewise.app.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.auth.ui.AuthColors
import com.fridgewise.app.feature.auth.ui.AuthCurvedWaveHeader
import com.fridgewise.app.feature.auth.ui.AuthFooterLinkRow
import com.fridgewise.app.feature.auth.ui.AuthGoogleButton
import com.fridgewise.app.feature.auth.ui.AuthInlineErrorBanner
import com.fridgewise.app.feature.auth.ui.AuthMetrics
import com.fridgewise.app.feature.auth.ui.AuthPrimaryButton
import com.fridgewise.app.feature.auth.ui.AuthShapes
import com.fridgewise.app.feature.auth.ui.AuthSplitTitle
import com.fridgewise.app.feature.auth.ui.AuthSubtitle
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.feature.auth.ui.AuthUnderlineTextField
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.ui.theme.FridgeWiseTheme

@Composable
fun AuthRoute(
    state: AuthUiState.SignedOut,
    onSignIn: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToSignUp: () -> Unit = {},
    onNavigateToForgotPassword: (String) -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    onClearFieldError: (clearEmail: Boolean, clearPassword: Boolean) -> Unit = { _, _ -> },
) {
    var waveCoversStatusBar by remember { mutableStateOf(true) }
    ChompSystemBarsEffect(
        lightStatusBars = !waveCoversStatusBar,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )
    AuthScreen(
        state = state,
        onSignIn = onSignIn,
        onNavigateToSignUp = onNavigateToSignUp,
        onNavigateToForgotPassword = onNavigateToForgotPassword,
        onSignInWithGoogle = onSignInWithGoogle,
        onClearFieldError = onClearFieldError,
        onWaveCoversStatusBarChange = { waveCoversStatusBar = it },
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    state: AuthUiState.SignedOut,
    onSignIn: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToSignUp: () -> Unit = {},
    onNavigateToForgotPassword: (String) -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    onClearFieldError: (clearEmail: Boolean, clearPassword: Boolean) -> Unit = { _, _ -> },
    onWaveCoversStatusBarChange: (Boolean) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    val colors = AuthColors.current
    val focusManager = LocalFocusManager.current
    val isInspection = LocalInspectionMode.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = !isInspection && (WindowInsets.isImeVisible || imeBottomPx > 0)
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val statusBarTopDp = with(density) { statusBarTopPx.toDp() }

    val headerHeightState =
        animateDpAsState(
            targetValue =
                if (isImeVisible) {
                    statusBarTopDp + AuthMetrics.signInImeWaveExtraHeight
                } else {
                    AuthMetrics.signInWaveHeaderHeight
                },
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "signInWaveHeaderHeight",
        )
    val rightFractionState =
        animateFloatAsState(
            targetValue = if (isImeVisible) SIGN_IN_IME_RIGHT_FRACTION else SIGN_IN_DEFAULT_RIGHT_FRACTION,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "signInWaveRightFraction",
        )
    val illustrationFactorState =
        animateFloatAsState(
            targetValue = if (isImeVisible) 0f else 1f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "signInIllustrationFactor",
        )
    val topBodyGapState =
        animateDpAsState(
            targetValue = if (isImeVisible) 6.dp else 12.dp,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "signInTopBodyGap",
        )
    val subtitleGapState =
        animateDpAsState(
            targetValue = if (isImeVisible) 14.dp else 26.dp,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "signInSubtitleGap",
        )

    val waveCoversStatusBar by remember(statusBarTopPx) {
        derivedStateOf {
            if (statusBarTopPx <= 0) {
                true
            } else {
                val currentHeaderPx = with(density) { headerHeightState.value.toPx() }
                val waveRightBottomPx = currentHeaderPx * rightFractionState.value
                (waveRightBottomPx - scrollState.value) >= statusBarTopPx
            }
        }
    }
    LaunchedEffect(waveCoversStatusBar) {
        onWaveCoversStatusBarChange(waveCoversStatusBar)
    }

    val submit = {
        focusManager.clearFocus()
        onSignIn(email, password)
    }

    val bannerError =
        if (state.emailError == null && state.passwordError == null) {
            state.errorMessage?.asString()
        } else {
            null
        }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            AuthCurvedWaveHeader(
                height = AuthMetrics.signInWaveHeaderHeight,
                leftFraction = 0.88f,
                troughFraction = 1.0f,
                rightFraction = SIGN_IN_DEFAULT_RIGHT_FRACTION,
                heightProvider = { headerHeightState.value },
                rightFractionProvider = { rightFractionState.value },
            ) { idleFloatModifier ->
                Image(
                    painter = painterResource(R.drawable.illu_auth_sign_in),
                    contentDescription = stringResource(R.string.cd_auth_sign_in_illustration),
                    contentScale = ContentScale.Fit,
                    modifier =
                        idleFloatModifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .height(164.dp)
                            .graphicsLayer {
                                val factor = illustrationFactorState.value
                                alpha = factor
                                val s = 0.55f + 0.45f * factor
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            },
                )
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AuthMetrics.horizontalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(
                    Modifier.layout { _, _ ->
                        layout(0, topBodyGapState.value.roundToPx().coerceAtLeast(0)) {}
                    },
                )
                AuthSplitTitle(
                    firstPart = stringResource(R.string.auth_sign_in_title_first),
                    secondPart = stringResource(R.string.auth_sign_in_title_second),
                )
                Spacer(Modifier.height(6.dp))
                AuthSubtitle(text = stringResource(R.string.auth_subtitle))
                Spacer(
                    Modifier.layout { _, _ ->
                        layout(0, subtitleGapState.value.roundToPx().coerceAtLeast(0)) {}
                    },
                )

                AuthUnderlineTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        onClearFieldError(true, false)
                    },
                    label = stringResource(R.string.auth_email),
                    placeholder = stringResource(R.string.auth_email_placeholder),
                    error = state.emailError?.asString(),
                    enabled = !state.isSubmitting,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                    onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                    testTag = AuthTestTags.SIGN_IN_EMAIL,
                )

                Spacer(Modifier.height(AuthMetrics.fieldSpacing))

                AuthUnderlineTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        onClearFieldError(false, true)
                    },
                    label = stringResource(R.string.auth_password),
                    placeholder = stringResource(R.string.auth_password_placeholder),
                    error = state.passwordError?.asString(),
                    enabled = !state.isSubmitting,
                    isPassword = true,
                    passwordVisible = passwordVisible,
                    onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    onImeAction = submit,
                    testTag = AuthTestTags.SIGN_IN_PASSWORD,
                    passwordToggleTestTag = AuthTestTags.SIGN_IN_PASSWORD_TOGGLE,
                    bringIntoViewBottomClearance = AuthMetrics.authButtonBringIntoViewClearance,
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.CenterEnd)
                                .defaultMinSize(minHeight = AuthMetrics.minTouchTarget)
                                .clip(AuthShapes.button)
                                .clickable(
                                    enabled = !state.isSubmitting,
                                    role = Role.Button,
                                    onClick = {
                                        focusManager.clearFocus()
                                        onNavigateToForgotPassword(email)
                                    },
                                ).padding(horizontal = 4.dp)
                                .testTag(AuthTestTags.SIGN_IN_FORGOT_PASSWORD),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            text = stringResource(R.string.auth_forgot_password),
                            color = colors.textPrimary,
                            fontSize = AuthMetrics.errorFontSize,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = bannerError != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    AuthInlineErrorBanner(
                        message = bannerError.orEmpty(),
                        testTag = AuthTestTags.SIGN_IN_ERROR_BANNER,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                Spacer(Modifier.height(4.dp))

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_sign_in),
                    onClick = submit,
                    isLoading = state.isSubmitting,
                    testTag = AuthTestTags.SIGN_IN_SUBMIT,
                )

                Spacer(Modifier.height(AuthMetrics.buttonSpacing))

                AuthGoogleButton(
                    text = stringResource(R.string.auth_continue_with_google),
                    onClick = {
                        focusManager.clearFocus()
                        onSignInWithGoogle()
                    },
                    enabled = !state.isSubmitting,
                    testTag = AuthTestTags.SIGN_IN_GOOGLE,
                )

                Spacer(Modifier.height(16.dp))
            }

            Spacer(Modifier.weight(1f, fill = true))

            AuthFooterLinkRow(
                prefixText = stringResource(R.string.auth_new_user_prefix),
                actionText = stringResource(R.string.auth_create_account),
                onActionClick = onNavigateToSignUp,
                enabled = !state.isSubmitting,
                actionTestTag = AuthTestTags.SIGN_IN_CREATE_ACCOUNT,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

@Preview(name = "Sign In Light", showBackground = true, widthDp = 384, heightDp = 853)
@Composable
private fun AuthScreenPreview() {
    FridgeWiseTheme {
        AuthScreen(
            state = AuthUiState.SignedOut(),
            onSignIn = { _, _ -> },
        )
    }
}

private const val SIGN_IN_DEFAULT_RIGHT_FRACTION = 0.44f
private const val SIGN_IN_IME_RIGHT_FRACTION = 0.62f
