package com.fridgewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.fridgewise.app.ui.components.FridgeWiseBottomBar
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseErrorState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState
import com.fridgewise.app.ui.components.FridgeWiseStateTags
import com.fridgewise.app.ui.components.FridgeWiseWordmark
import com.fridgewise.app.ui.components.TopLevelDestination
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** FW-PL-04: shared components render, expose semantics and forward user actions. */
class DesignSystemComponentsTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun bottomBar_showsFiveTabs_marksSelected_andForwardsClicks() {
        var clicked: TopLevelDestination? = null
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeWiseBottomBar(
                    selected = TopLevelDestination.INVENTORY,
                    onSelect = { clicked = it },
                )
            }
        }

        listOf("Công thức", "Yêu thích", "Quét", "Tủ lạnh", "Báo cáo").forEach {
            composeRule.onNodeWithText(it).assertDoesNotExist()
            composeRule.onNodeWithContentDescription(it).assertIsDisplayed()
        }
        composeRule.onNodeWithTag(TopLevelDestination.SCAN.testTag).assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.INVENTORY.testTag).assertIsSelected()
        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertIsNotSelected()

        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        assertEquals(TopLevelDestination.REPORT, clicked)

        composeRule.onNodeWithTag(TopLevelDestination.SCAN.testTag).performClick()
        assertEquals(TopLevelDestination.SCAN, clicked)
    }

    @Test
    fun bottomBar_whenPrimaryOrNullSelected_unselectsRegularTabs_andUpdatesSelection() {
        var selected by mutableStateOf<TopLevelDestination?>(TopLevelDestination.RECIPES)
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeWiseBottomBar(
                    selected = selected,
                    onSelect = { selected = it },
                )
            }
        }

        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertIsSelected()

        selected = TopLevelDestination.SCAN
        TopLevelDestination.entries
            .filter { !it.isPrimaryAction }
            .forEach { composeRule.onNodeWithTag(it.testTag).assertIsNotSelected() }

        selected = null
        TopLevelDestination.entries
            .filter { !it.isPrimaryAction }
            .forEach { composeRule.onNodeWithTag(it.testTag).assertIsNotSelected() }

        composeRule.onNodeWithTag(TopLevelDestination.FAVORITES.testTag).performClick()
        composeRule.onNodeWithTag(TopLevelDestination.FAVORITES.testTag).assertIsSelected()
    }

    @Test
    fun errorState_showsMessage_andRetries() {
        var retries = 0
        composeRule.setContent {
            FridgeWiseTheme { FridgeWiseErrorState(message = "Không có kết nối.", onRetry = { retries++ }) }
        }

        composeRule.onNodeWithText("Đã có lỗi").assertIsDisplayed()
        composeRule.onNodeWithText("Không có kết nối.").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun emptyState_withAction_invokesAction() {
        var actions = 0
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeWiseEmptyState(
                    "Không có món phù hợp",
                    "Thử bỏ bộ lọc.",
                    actionLabel = "Bỏ lọc",
                    onAction = { actions++ },
                )
            }
        }

        composeRule.onNodeWithTag(FridgeWiseStateTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Bỏ lọc").performClick()
        assertEquals(1, actions)
    }

    @Test
    fun loadingState_isDisplayed() {
        composeRule.setContent { FridgeWiseTheme { FridgeWiseLoadingState() } }

        composeRule.onNodeWithTag(FridgeWiseStateTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Đang tải…").assertIsDisplayed()
    }

    @Test
    fun wordmark_isReadAsSingleAppName() {
        composeRule.setContent { FridgeWiseTheme { FridgeWiseWordmark() } }

        composeRule.onNodeWithContentDescription("FridgeWise").assertIsDisplayed()
    }
}
