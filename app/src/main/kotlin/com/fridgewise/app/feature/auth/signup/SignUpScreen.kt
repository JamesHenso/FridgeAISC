package com.fridgewise.app.feature.auth.signup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.auth.domain.model.SignUpField
import com.fridgewise.app.feature.auth.ui.AuthColors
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
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme

@Composable
fun SignUpRoute(
    onSignedUp: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    isGoogleSubmitting: Boolean = false,
    googleErrorMessage: UiText? = null,
    onSignUpWithGoogle: () -> Unit = {},
    viewModel: SignUpViewModel = hiltViewModel(),
) {
    ChompSystemBarsEffect(
        lightStatusBars = true,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.submitStatus) {
        if (state.submitStatus == SubmitStatus.Success) {
            viewModel.onSuccessHandled()
            onSignedUp()
        }
    }

    val status = state.submitStatus
    if (status is SubmitStatus.AwaitingEmailConfirmation) {
        EmailConfirmationScreen(email = status.email, onBackToSignIn = onNavigateToSignIn)
    } else {
        SignUpScreen(
            state = state,
            onNameChange = viewModel::onNameChange,
            onEmailChange = viewModel::onEmailChange,
            onPasswordChange = viewModel::onPasswordChange,
            onAcceptedTermsChange = viewModel::onAcceptedTermsChange,
            onTogglePasswordVisibility = viewModel::onTogglePasswordVisibility,
            onSubmit = viewModel::onSubmit,
            onDismissError = viewModel::onDismissError,
            onNavigateToSignIn = onNavigateToSignIn,
            modifier = modifier,
            onSignUpWithGoogle = onSignUpWithGoogle,
            isGoogleSubmitting = isGoogleSubmitting,
            googleErrorMessage = googleErrorMessage,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignUpScreen(
    state: SignUpUiState,
    onNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onAcceptedTermsChange: (Boolean) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    onDismissError: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    onSignUpWithGoogle: () -> Unit = {},
    isGoogleSubmitting: Boolean = false,
    googleErrorMessage: UiText? = null,
) {
    val colors = AuthColors.current
    val focusManager = LocalFocusManager.current
    val isInspection = LocalInspectionMode.current
    val isImeVisible = WindowInsets.isImeVisible
    val enabled = !state.isSubmitting && !isGoogleSubmitting
    val submit = {
        focusManager.clearFocus()
        if (state.canSubmit && !isGoogleSubmitting) {
            onSubmit()
        }
    }
    val bannerMessage = (state.submitStatus as? SubmitStatus.Failed)?.message ?: googleErrorMessage

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !isImeVisible,
                enter =
                    slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 2 } +
                        fadeIn(tween(260)),
                exit =
                    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 2 } +
                        fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                AsyncImage(
                    model = R.drawable.img_auth_signup_vegetables,
                    contentDescription = stringResource(R.string.cd_auth_signup_vegetables),
                    contentScale = ContentScale.FillWidth,
                    placeholder =
                        if (isInspection) {
                            painterResource(R.drawable.img_auth_signup_vegetables)
                        } else {
                            null
                        },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(VEGETABLES_ASPECT_RATIO)
                            .heightIn(max = AuthMetrics.signUpVegetablesMaxHeight)
                            .testTag(AuthTestTags.SIGN_UP_VEGETABLES),
                )
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = AuthMetrics.horizontalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(16.dp))
                AuthSplitTitle(
                    firstPart = stringResource(R.string.auth_signup_title_first),
                    secondPart = stringResource(R.string.auth_signup_title_second),
                )
                Spacer(Modifier.height(6.dp))
                AuthSubtitle(text = stringResource(R.string.auth_subtitle))
                Spacer(Modifier.height(22.dp))

                AuthUnderlineTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = stringResource(R.string.auth_full_name),
                    placeholder = stringResource(R.string.auth_full_name_placeholder),
                    error = state.fieldErrors[SignUpField.NAME]?.asString(),
                    enabled = enabled,
                    imeAction = ImeAction.Next,
                    onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                    testTag = AuthTestTags.SIGN_UP_NAME,
                )

                Spacer(Modifier.height(16.dp))

                AuthUnderlineTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    label = stringResource(R.string.auth_email),
                    placeholder = stringResource(R.string.auth_email_placeholder),
                    error = state.fieldErrors[SignUpField.EMAIL]?.asString(),
                    enabled = enabled,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                    onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                    testTag = AuthTestTags.SIGN_UP_EMAIL,
                )

                Spacer(Modifier.height(16.dp))

                AuthUnderlineTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = stringResource(R.string.auth_password),
                    placeholder = stringResource(R.string.auth_password_placeholder),
                    error = state.fieldErrors[SignUpField.PASSWORD]?.asString(),
                    enabled = enabled,
                    isPassword = true,
                    passwordVisible = state.isPasswordVisible,
                    onTogglePasswordVisibility = onTogglePasswordVisibility,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    onImeAction = submit,
                    testTag = AuthTestTags.SIGN_UP_PASSWORD,
                    passwordToggleTestTag = AuthTestTags.SIGN_UP_PASSWORD_TOGGLE,
                )

                Spacer(Modifier.height(12.dp))

                val termsError = state.fieldErrors[SignUpField.TERMS]?.asString()
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(AuthShapes.banner)
                                .toggleable(
                                    value = state.acceptedTerms,
                                    enabled = enabled,
                                    role = Role.Checkbox,
                                    onValueChange = onAcceptedTermsChange,
                                ).defaultMinSize(minHeight = AuthMetrics.minTouchTarget)
                                .padding(vertical = 4.dp)
                                .testTag(AuthTestTags.SIGN_UP_TERMS)
                                .semantics {
                                    if (termsError != null) error(termsError)
                                },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.acceptedTerms,
                            onCheckedChange = null,
                            enabled = enabled,
                            colors =
                                CheckboxDefaults.colors(
                                    checkedColor = colors.brandGreen,
                                    uncheckedColor = if (termsError != null) colors.errorRed else colors.textSecondary,
                                    checkmarkColor = colors.onBrandGreen,
                                ),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_signup_terms_label),
                            color = if (termsError != null) colors.errorRed else colors.textSecondary,
                            fontSize = AuthMetrics.linkFontSize,
                            lineHeight = AuthMetrics.subtitleLineHeight,
                        )
                    }
                    AnimatedVisibility(
                        visible = termsError != null,
                        enter = fadeIn(tween(160)) + expandVertically(),
                        exit = fadeOut(tween(120)) + shrinkVertically(),
                    ) {
                        Text(
                            text = termsError.orEmpty(),
                            color = colors.errorRed,
                            fontSize = AuthMetrics.errorFontSize,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = bannerMessage != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    AuthInlineErrorBanner(
                        message = bannerMessage?.asString().orEmpty(),
                        testTag = AuthTestTags.SIGN_UP_ERROR_BANNER,
                        dismissLabel =
                            if (state.submitStatus is SubmitStatus.Failed) {
                                stringResource(R.string.auth_dismiss)
                            } else {
                                null
                            },
                        onDismiss =
                            if (state.submitStatus is SubmitStatus.Failed) {
                                onDismissError
                            } else {
                                null
                            },
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }

                Spacer(Modifier.height(22.dp))

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_sign_up),
                    onClick = submit,
                    isLoading = state.isSubmitting,
                    enabled = state.canSubmit && !isGoogleSubmitting,
                    testTag = AuthTestTags.SIGN_UP_SUBMIT,
                    progressTestTag = AuthTestTags.SIGN_UP_PROGRESS,
                )

                Spacer(Modifier.height(12.dp))

                AuthGoogleButton(
                    text = stringResource(R.string.auth_sign_up_with_google),
                    onClick = {
                        focusManager.clearFocus()
                        onSignUpWithGoogle()
                    },
                    isLoading = isGoogleSubmitting,
                    enabled = !state.isSubmitting,
                    testTag = AuthTestTags.SIGN_UP_GOOGLE,
                )

                Spacer(Modifier.height(10.dp))

                AuthFooterLinkRow(
                    prefixText = stringResource(R.string.auth_already_have_account_prefix),
                    actionText = stringResource(R.string.auth_log_in),
                    onActionClick = onNavigateToSignIn,
                    enabled = enabled,
                    actionTestTag = AuthTestTags.SIGN_UP_LOG_IN,
                )

                Spacer(Modifier.height(if (isImeVisible) 24.dp else 148.dp))
            }
        }
    }
}

@Composable
fun EmailConfirmationScreen(
    email: String,
    onBackToSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuthColors.current
    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = AuthMetrics.horizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.auth_signup_confirmation_title),
                    fontFamily = DisplayFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                AuthSubtitle(
                    text = stringResource(R.string.auth_signup_confirmation_message, email),
                    modifier = Modifier.testTag(AuthTestTags.SIGN_UP_CONFIRMATION_MESSAGE),
                )
                Spacer(Modifier.height(24.dp))
                AuthPrimaryButton(
                    text = stringResource(R.string.auth_back_to_sign_in),
                    onClick = onBackToSignIn,
                    testTag = AuthTestTags.FORGOT_BACK_TO_SIGN_IN,
                )
            }
        }
    }
}

private const val VEGETABLES_ASPECT_RATIO = 1080f / 396f

@Preview(name = "Create Account Light", showBackground = true, widthDp = 384, heightDp = 853)
@Composable
private fun SignUpScreenPreview() {
    FridgeWiseTheme {
        SignUpScreen(
            state = SignUpUiState(),
            onNameChange = {},
            onEmailChange = {},
            onPasswordChange = {},
            onAcceptedTermsChange = {},
            onTogglePasswordVisibility = {},
            onSubmit = {},
            onDismissError = {},
            onNavigateToSignIn = {},
        )
    }
}
