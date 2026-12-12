package com.fridgewise.app.feature.profile.password

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.auth.ui.AuthMetrics
import com.fridgewise.app.feature.auth.ui.AuthSplitTitle
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.profile.edit.FieldError
import com.fridgewise.app.feature.profile.edit.FieldLabel
import com.fridgewise.app.feature.profile.ui.ProfilePillButton
import com.fridgewise.app.feature.profile.ui.ProfileTextField
import com.fridgewise.app.feature.profile.ui.ProfileTypography
import com.fridgewise.app.feature.profile.ui.ProfileUiTokens
import com.fridgewise.app.feature.profile.ui.ProfileWaveScaffold

@Composable
fun ChangePasswordRoute(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChangePasswordViewModel = hiltViewModel(),
) {
    var waveCoversStatusBar by remember { mutableStateOf(true) }
    ChompSystemBarsEffect(
        lightStatusBars = !waveCoversStatusBar,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.errorMessage?.asString()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ChangePasswordUiEffect.Saved -> onSaved()
            }
        }
    }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(errorText)
        }
    }

    Box {
        ChangePasswordScreen(
            state = uiState,
            modifier = modifier,
            onBack = onBack,
            onCurrentChange = viewModel::onCurrentPasswordChange,
            onNewChange = viewModel::onNewPasswordChange,
            onConfirmChange = viewModel::onConfirmPasswordChange,
            onSubmit = viewModel::submit,
            onWaveCoversStatusBarChange = { waveCoversStatusBar = it },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChangePasswordScreen(
    state: ChangePasswordUiState,
    onBack: () -> Unit,
    onCurrentChange: (String) -> Unit,
    onNewChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onWaveCoversStatusBarChange: (Boolean) -> Unit = {},
) {
    var showCurrent by rememberSaveable { mutableStateOf(false) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    var showConfirm by rememberSaveable { mutableStateOf(false) }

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
                    statusBarTopDp + AuthMetrics.forgotImeWaveExtraHeight
                } else {
                    CHANGE_WAVE_HEADER_HEIGHT
                },
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "changePasswordWaveHeaderHeight",
        )
    val illustrationFactorState =
        animateFloatAsState(
            targetValue = if (isImeVisible) 0f else 1f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "changePasswordIllustrationFactor",
        )

    ProfileWaveScaffold(
        onBack = onBack,
        onWaveCoversStatusBarChange = onWaveCoversStatusBarChange,
        waveHeight = CHANGE_WAVE_HEADER_HEIGHT,
        waveHeightProvider = { headerHeightState.value },
        modifier = modifier,
        bottomBar = {
            ProfilePillButton(
                label = stringResource(R.string.password_change_submit),
                enabled = !state.isSubmitting,
                onClick = onSubmit,
                testTag = "changePasswordSubmit",
            )
        },
        waveContent = { idleFloatModifier ->
            Image(
                painter = painterResource(R.drawable.illu_auth_forgot_password),
                contentDescription = stringResource(R.string.cd_auth_forgot_illustration),
                contentScale = ContentScale.Fit,
                modifier =
                    idleFloatModifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = 14.dp)
                        .fillMaxWidth()
                        .height(CHANGE_ILLUSTRATION_HEIGHT)
                        .graphicsLayer {
                            val factor = illustrationFactorState.value
                            alpha = factor
                            val s = 0.72f + 0.28f * factor
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(16.dp))
            AuthSplitTitle(
                firstPart = stringResource(R.string.password_change_title_first),
                secondPart = stringResource(R.string.password_change_title_second),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))

            FieldLabel(stringResource(R.string.password_change_current_label))
            ProfileTextField(
                value = state.currentPassword,
                onValueChange = onCurrentChange,
                enabled = !state.isSubmitting,
                isError = state.currentError != null,
                leadingIcon = Icons.Outlined.Lock,
                visualTransformation = passwordTransformation(showCurrent),
                keyboardOptions = passwordKeyboardOptions(ImeAction.Next),
                trailing = {
                    VisibilityToggle(
                        visible = showCurrent,
                        onToggle = { showCurrent = !showCurrent },
                    )
                },
                testTag = "changePasswordCurrent",
            )
            PasswordFieldError(state.currentError?.asString())

            FieldLabel(stringResource(R.string.password_change_new_label))
            ProfileTextField(
                value = state.newPassword,
                onValueChange = onNewChange,
                enabled = !state.isSubmitting,
                isError = state.newError != null,
                leadingIcon = Icons.Outlined.Lock,
                visualTransformation = passwordTransformation(showNew),
                keyboardOptions = passwordKeyboardOptions(ImeAction.Next),
                trailing = {
                    VisibilityToggle(
                        visible = showNew,
                        onToggle = { showNew = !showNew },
                    )
                },
                testTag = "changePasswordNew",
            )
            if (state.newError != null) {
                FieldError(state.newError.asString())
            } else {
                Text(
                    text = stringResource(R.string.password_change_min_helper),
                    style = ProfileTypography.Subtitle,
                    modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 14.dp),
                )
            }

            FieldLabel(stringResource(R.string.password_change_confirm_label))
            ProfileTextField(
                value = state.confirmPassword,
                onValueChange = onConfirmChange,
                enabled = !state.isSubmitting,
                isError = state.confirmError != null,
                leadingIcon = Icons.Outlined.Lock,
                visualTransformation = passwordTransformation(showConfirm),
                keyboardOptions = passwordKeyboardOptions(ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!state.isSubmitting) onSubmit() }),
                trailing = {
                    VisibilityToggle(
                        visible = showConfirm,
                        onToggle = { showConfirm = !showConfirm },
                    )
                },
                testTag = "changePasswordConfirm",
            )
            PasswordFieldError(state.confirmError?.asString())
        }
    }
}

@Composable
private fun PasswordFieldError(error: String?) {
    if (error != null) {
        FieldError(error)
    } else {
        Spacer(Modifier.padding(bottom = 20.dp))
    }
}

@Composable
private fun VisibilityToggle(
    visible: Boolean,
    onToggle: () -> Unit,
) {
    IconButton(onClick = onToggle, modifier = Modifier.size(48.dp)) {
        Icon(
            painter = painterResource(if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye_on),
            contentDescription =
                stringResource(
                    if (visible) R.string.password_change_cd_hide else R.string.password_change_cd_show,
                ),
            tint = ProfileUiTokens.Faint,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun passwordTransformation(visible: Boolean): VisualTransformation =
    if (visible) VisualTransformation.None else PasswordVisualTransformation()

private fun passwordKeyboardOptions(imeAction: ImeAction): KeyboardOptions =
    KeyboardOptions(
        keyboardType = KeyboardType.Password,
        autoCorrectEnabled = false,
        imeAction = imeAction,
    )

private val CHANGE_WAVE_HEADER_HEIGHT = 276.dp
private val CHANGE_ILLUSTRATION_HEIGHT = 188.dp
