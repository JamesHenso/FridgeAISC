package com.fridgewise.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.fridgewise.app.feature.foundation.FoundationScreen
import com.fridgewise.app.feature.foundation.FoundationUiState
import org.junit.Rule
import org.junit.Test

class FoundationScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun rendersReadyState() {
        composeRule.setContent {
            FoundationScreen(FoundationUiState.Ready("FridgeWise", "Ready"), onRetry = {})
        }
        composeRule.onNodeWithText("FridgeWise").assertIsDisplayed()
        composeRule.onNodeWithText("Ready").assertIsDisplayed()
    }
}
