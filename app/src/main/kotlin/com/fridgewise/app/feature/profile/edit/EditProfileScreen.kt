package com.fridgewise.app.feature.profile.edit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.profile.ui.ProfilePillButton
import com.fridgewise.app.feature.profile.ui.ProfileTextField
import com.fridgewise.app.feature.profile.ui.ProfileTypography
import com.fridgewise.app.feature.profile.ui.ProfileUiTokens
import com.fridgewise.app.feature.profile.ui.ProfileWaveAvatar
import com.fridgewise.app.feature.profile.ui.ProfileWaveScaffold

@Composable
fun EditProfileRoute(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditProfileViewModel = hiltViewModel(),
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
                EditProfileUiEffect.Saved -> onSaved()
            }
        }
    }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(errorText)
        }
    }

    Box {
        EditProfileScreen(
            state = uiState,
            modifier = modifier,
            onBack = onBack,
            onNameChange = viewModel::onNameChange,
            onSave = viewModel::save,
            onRetry = viewModel::load,
            onWaveCoversStatusBarChange = { waveCoversStatusBar = it },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding(),
        )
    }
}

@Composable
fun EditProfileScreen(
    state: EditProfileUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    onWaveCoversStatusBarChange: (Boolean) -> Unit = {},
) {
    ProfileWaveScaffold(
        onBack = onBack,
        onWaveCoversStatusBarChange = onWaveCoversStatusBarChange,
        modifier = modifier,
        bottomBar = {
            ProfilePillButton(
                label = stringResource(R.string.profile_save),
                enabled = state.canSave,
                onClick = onSave,
                testTag = "editProfileSave",
            )
        },
        waveContent = { idleFloatModifier ->
            ProfileWaveAvatar(
                name = state.name,
                email = state.email,
                avatarUrl = state.avatarUrl,
                modifier = idleFloatModifier.align(Alignment.Center),
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.profile_title),
                style = ProfileTypography.HeroTitle,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
            )

            if (!state.hasProfile && state.loadError != null) {
                FieldError(state.loadError.asString())
                ProfilePillButton(
                    label = stringResource(R.string.state_retry),
                    enabled = !state.isLoading,
                    onClick = onRetry,
                    testTag = "editProfileRetry",
                )
                Spacer(Modifier.height(16.dp))
            }
            FieldLabel(stringResource(R.string.profile_name_label))
            ProfileTextField(
                value = state.name,
                onValueChange = onNameChange,
                enabled = state.hasProfile && !state.isLoading && !state.isSaving,
                isError = state.nameError != null,
                leadingIcon = Icons.Outlined.Person,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions = KeyboardActions(onDone = { if (state.canSave) onSave() }),
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = ProfileUiTokens.Sub,
                        modifier = Modifier.size(20.dp),
                    )
                },
                testTag = "editProfileName",
            )
            if (state.nameError != null) {
                FieldError(state.nameError.asString())
            } else {
                Spacer(Modifier.padding(bottom = 20.dp))
            }

            FieldLabel(stringResource(R.string.profile_email_label))
            ProfileTextField(
                value = state.email,
                onValueChange = {},
                enabled = false,
                readOnlyStyle = true,
                leadingIcon = Icons.Outlined.MailOutline,
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = ProfileUiTokens.Faint,
                        modifier = Modifier.size(20.dp),
                    )
                },
                testTag = "editProfileEmail",
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun FieldLabel(text: String) {
    Text(
        text = text,
        style = ProfileTypography.FieldLabel,
        modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
    )
}

@Composable
internal fun FieldError(text: String) {
    Text(
        text = text,
        style = ProfileTypography.Error,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 14.dp),
    )
}
