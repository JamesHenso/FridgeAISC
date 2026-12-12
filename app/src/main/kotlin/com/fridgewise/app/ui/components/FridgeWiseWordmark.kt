package com.fridgewise.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.fridgewise.app.R
import com.fridgewise.app.feature.inventory.InventoryUiTokens
import com.fridgewise.app.ui.theme.FridgeWiseTheme

/**
 * Brand wordmark from docs/UI_REFERENCE.md §2: "Fridge" in tertiary + "Wise" in primary, Bold.
 * Read by accessibility services as a single "FridgeWise" label.
 */
@Composable
fun FridgeWiseWordmark(
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineSmall,
    showTagline: Boolean = false,
    maxLines: Int = 1,
    softWrap: Boolean = false,
    autoSize: TextAutoSize? = null,
    onGreenHeader: Boolean = false,
) {
    val appName = stringResource(R.string.app_name)
    val fridge = stringResource(R.string.wordmark_fridge)
    val wise = stringResource(R.string.wordmark_wise)
    val colors = MaterialTheme.colorScheme
    val fridgeColor = if (onGreenHeader) InventoryUiTokens.HeaderWordmarkTint else colors.tertiary
    val wiseColor = if (onGreenHeader) InventoryUiTokens.HeaderWordmarkTint else colors.primary
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = appName },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text =
                buildAnnotatedString {
                    withStyle(SpanStyle(color = fridgeColor)) { append(fridge) }
                    withStyle(SpanStyle(color = wiseColor)) { append(wise) }
                },
            style = style.copy(fontWeight = FontWeight.Bold),
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = TextOverflow.Ellipsis,
            autoSize = autoSize,
        )
        if (showTagline) {
            Text(
                text = stringResource(R.string.wordmark_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = if (onGreenHeader) InventoryUiTokens.HeaderWordmarkTint else colors.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Wordmark · Light", showBackground = true)
@Composable
private fun FridgeWiseWordmarkPreview() {
    FridgeWiseTheme { FridgeWiseWordmark(showTagline = true) }
}
