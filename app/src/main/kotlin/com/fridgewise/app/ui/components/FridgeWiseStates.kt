package com.fridgewise.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fridgewise.app.R
import com.fridgewise.app.ui.theme.FridgeWiseTheme

/*
 * Shared full-screen states for every XxxUiState (Loading / Empty / Error), FW-PL-04.
 * Screens render these instead of re-implementing spinners and messages, so wording,
 * spacing and accessibility stay consistent across features.
 */

object FridgeWiseStateTags {
    const val LOADING = "fwStateLoading"
    const val EMPTY = "fwStateEmpty"
    const val ERROR = "fwStateError"
}

@Composable
fun FridgeWiseLoadingState(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.state_loading),
) {
    StateLayout(modifier.testTag(FridgeWiseStateTags.LOADING)) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FridgeWiseEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    StateLayout(modifier.testTag(FridgeWiseStateTags.EMPTY)) {
        StateCard(title = title, message = message, titleColor = MaterialTheme.colorScheme.onSurface)
        if (actionLabel != null && onAction != null) {
            OutlinedButton(onClick = onAction, shape = MaterialTheme.shapes.extraLarge) { Text(actionLabel) }
        }
    }
}

@Composable
fun FridgeWiseErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.state_error_title),
) {
    StateLayout(
        modifier
            .testTag(FridgeWiseStateTags.ERROR)
            // Announce the error to TalkBack when it appears.
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        StateCard(title = title, message = message, titleColor = MaterialTheme.colorScheme.error)
        Button(onClick = onRetry, shape = MaterialTheme.shapes.extraLarge) {
            Text(stringResource(R.string.state_retry))
        }
    }
}

@Composable
private fun StateLayout(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

@Composable
private fun StateCard(
    title: String,
    message: String,
    titleColor: androidx.compose.ui.graphics.Color,
) {
    FridgeWiseCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = titleColor)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(name = "States · Light", showBackground = true, heightDp = 900)
@Composable
private fun FridgeWiseStatesPreview() {
    FridgeWiseTheme {
        Column {
            Box(Modifier.weight(1f)) { FridgeWiseLoadingState() }
            Box(Modifier.weight(1f)) {
                FridgeWiseEmptyState("Chưa có công thức", "Thử bỏ bộ lọc.", actionLabel = "Bỏ lọc", onAction = {})
            }
            Box(Modifier.weight(1f)) { FridgeWiseErrorState("Không tải được dữ liệu.", onRetry = {}) }
        }
    }
}
