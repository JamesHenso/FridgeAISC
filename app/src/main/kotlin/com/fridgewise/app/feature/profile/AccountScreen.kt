package com.fridgewise.app.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.ui.ProfileCard
import com.fridgewise.app.feature.profile.ui.ProfileListRow
import com.fridgewise.app.feature.profile.ui.ProfileSectionHeader
import com.fridgewise.app.feature.profile.ui.ProfileTypography
import com.fridgewise.app.feature.profile.ui.ProfileUiTokens
import com.fridgewise.app.feature.profile.ui.ProfileWaveAvatar
import com.fridgewise.app.feature.profile.ui.ProfileWaveScaffold
import com.fridgewise.app.ui.theme.BodyFontFamily

/** SavedStateHandle key used to pass a one-shot "updated" snackbar string res back to Account. */
const val ACCOUNT_RESULT_KEY = "account_result_message"

@Composable
fun AccountRoute(
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onEditProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onManageFridges: () -> Unit,
    resultMessages: SavedStateHandle,
    modifier: Modifier = Modifier,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    var waveCoversStatusBar by remember { mutableStateOf(true) }
    ChompSystemBarsEffect(
        lightStatusBars = !waveCoversStatusBar,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = androidx.compose.runtime.remember { SnackbarHostState() }

    val updatedText = stringResource(R.string.account_updated_message)
    val passwordChangedText = stringResource(R.string.password_change_success)
    androidx.compose.runtime.LaunchedEffect(resultMessages, updatedText, passwordChangedText) {
        resultMessages.getStateFlow(ACCOUNT_RESULT_KEY, 0).collect { pendingMessage ->
            if (pendingMessage != 0) {
                resultMessages[ACCOUNT_RESULT_KEY] = 0
                snackbarHostState.showSnackbar(
                    when (pendingMessage) {
                        R.string.password_change_success -> passwordChangedText
                        else -> updatedText
                    },
                )
            }
        }
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    Box {
        AccountScreen(
            state = uiState,
            modifier = modifier,
            onBack = onBack,
            onEditProfile = onEditProfile,
            onChangePassword = onChangePassword,
            onManageFridges = onManageFridges,
            onSignOutClick = viewModel::requestSignOut,
            onSignOutDismiss = viewModel::dismissSignOut,
            onSignOutConfirm = { viewModel.confirmSignOut(onSignOut) },
            onRetry = viewModel::refresh,
            onSignInAgain = { viewModel.confirmSignOut(onSignOut) },
            onWaveCoversStatusBarChange = { waveCoversStatusBar = it },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding(),
        )
    }
}

@Composable
fun AccountScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onManageFridges: () -> Unit,
    onSignOutClick: () -> Unit,
    onSignOutDismiss: () -> Unit,
    onSignOutConfirm: () -> Unit,
    onRetry: () -> Unit,
    onSignInAgain: () -> Unit,
    modifier: Modifier = Modifier,
    onWaveCoversStatusBarChange: (Boolean) -> Unit = {},
) {
    ProfileWaveScaffold(
        onBack = onBack,
        onWaveCoversStatusBarChange = onWaveCoversStatusBarChange,
        modifier = modifier,
        waveContent = { idleFloatModifier ->
            when (val section = state.profile) {
                is ProfileSection.Loaded -> {
                    AccountWaveAvatar(
                        profile = section.profile,
                        onClick = onEditProfile,
                        modifier =
                            idleFloatModifier
                                .align(Alignment.Center),
                    )
                }

                else -> {
                    Box(
                        modifier =
                            idleFloatModifier
                                .align(Alignment.Center)
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(ProfileUiTokens.AvatarPlaceholder),
                    )
                }
            }
        },
    ) {
        when (val section = state.profile) {
            ProfileSection.Loading -> {
                AccountHeroSkeleton()
            }

            is ProfileSection.Loaded -> {
                AccountHero(section.profile)
            }

            is ProfileSection.Error -> {
                Spacer(Modifier.height(16.dp))
                AccountHeaderError(
                    section = section,
                    onRetry = onRetry,
                    onSignInAgain = onSignInAgain,
                )
            }
        }

        ProfileSectionHeader(stringResource(R.string.account_section_settings))
        ProfileListRow(
            title = stringResource(R.string.profile_title),
            desc = stringResource(R.string.account_row_profile_desc),
            icon = Icons.Outlined.Person,
            onClick = onEditProfile,
            testTag = "accountEditProfile",
        )
        Spacer(Modifier.height(8.dp))
        ProfileListRow(
            title = stringResource(R.string.account_manage_fridges),
            desc = fridgeRowDesc(state.fridgeSummary),
            iconRes = R.drawable.ic_fridge_kitchen,
            onClick = onManageFridges,
            testTag = "accountManageFridges",
        )

        ProfileSectionHeader(stringResource(R.string.account_section_security))
        val canChangePassword =
            (state.profile as? ProfileSection.Loaded)?.profile?.canChangePassword == true
        if (canChangePassword) {
            ProfileListRow(
                title = stringResource(R.string.account_change_password),
                desc = stringResource(R.string.account_change_password_desc),
                icon = Icons.Outlined.Lock,
                onClick = onChangePassword,
                testTag = "accountChangePassword",
            )
            Spacer(Modifier.height(8.dp))
        }
        ProfileListRow(
            title = stringResource(R.string.action_sign_out),
            desc = stringResource(R.string.account_sign_out_desc),
            icon = Icons.AutoMirrored.Outlined.ExitToApp,
            onClick = onSignOutClick,
            danger = true,
            testTag = "accountSignOut",
        )
        Spacer(Modifier.height(24.dp))
    }

    if (state.isSignOutDialogVisible) {
        AlertDialog(
            onDismissRequest = onSignOutDismiss,
            shape = RoundedCornerShape(20.dp),
            containerColor = ProfileUiTokens.Card,
            title = {
                Text(
                    text = stringResource(R.string.account_sign_out_title),
                    style = ProfileTypography.StatsValue,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.account_sign_out_message),
                    style = ProfileTypography.Subtitle,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onSignOutConfirm,
                    modifier = Modifier.testTag("accountSignOutConfirm"),
                ) {
                    Text(
                        text = stringResource(R.string.account_sign_out_confirm),
                        style = ProfileTypography.RowTitle,
                        color = ProfileUiTokens.Danger,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onSignOutDismiss) {
                    Text(
                        text = stringResource(R.string.account_sign_out_cancel),
                        style = ProfileTypography.RowTitle,
                        color = ProfileUiTokens.Ink,
                    )
                }
            },
        )
    }
}

/** 88dp avatar with a 3dp white ring, centered in the wave; tap → edit profile. */
@Composable
private fun AccountWaveAvatar(
    profile: UserProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editCd = stringResource(R.string.account_cd_edit_avatar)
    ProfileWaveAvatar(
        name = profile.name,
        email = profile.email,
        avatarUrl = profile.avatarUrl,
        modifier =
            modifier
                .semantics { contentDescription = editCd }
                .clip(CircleShape)
                .clickable(onClick = onClick),
    )
}

@Composable
private fun AccountHero(profile: UserProfile) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = profile.name.ifBlank { profile.email },
            style = ProfileTypography.HeroTitle,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = profile.email,
            style = ProfileTypography.Subtitle,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun fridgeRowDesc(summary: FridgeSummary?): String {
    val name = summary?.activeFridgeName
    val count = summary?.fridgeCount ?: 0
    return if (name.isNullOrBlank()) {
        stringResource(R.string.account_manage_fridges_desc)
    } else if (count > 1) {
        stringResource(R.string.account_fridge_using_count, name, count)
    } else {
        stringResource(R.string.account_fridge_using, name)
    }
}

@Composable
private fun AccountHeroSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .width(140.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ProfileUiTokens.AvatarPlaceholder),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier =
                Modifier
                    .width(110.dp)
                    .height(13.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ProfileUiTokens.AvatarPlaceholder),
        )
    }
}

@Composable
private fun AccountHeaderError(
    section: ProfileSection.Error,
    onRetry: () -> Unit,
    onSignInAgain: () -> Unit,
) {
    ProfileCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = section.message.asString(),
                fontFamily = BodyFontFamily,
                style = ProfileTypography.Subtitle,
                color = ProfileUiTokens.Danger,
                modifier = Modifier.weight(1f),
            )
            if (section.isUnauthorized) {
                TextButton(onClick = onSignInAgain) {
                    Text(
                        text = stringResource(R.string.account_sign_in_again),
                        style = ProfileTypography.FieldLabel,
                        color = ProfileUiTokens.Accent,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                    )
                }
            } else {
                TextButton(onClick = onRetry) {
                    Text(
                        text = stringResource(R.string.state_retry),
                        style = ProfileTypography.FieldLabel,
                        color = ProfileUiTokens.Accent,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}
