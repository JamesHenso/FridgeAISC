package com.fridgewise.app.feature.inventory

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.InventorySummary
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class InventoryScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun content(query: String = "") =
        InventoryUiState.Content(
            dashboard =
                InventoryDashboard(
                    fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                    summary = InventorySummary(0, 0, 0, 0, 0, LocalDate.of(2026, 11, 28), 3),
                    foods = emptyList(),
                ),
            query = query,
        )

    @Test
    fun alwaysVisibleSearchSurvivesStateRestoration() {
        val restoration = StateRestorationTester(composeRule)
        val state = mutableStateOf(content())
        restoration.setContent {
            FridgeWiseTheme {
                InventoryScreen(
                    state = state.value,
                    onRefresh = {},
                    onFilterSelected = {},
                    onQueryChange = { state.value = state.value.copy(query = it) },
                )
            }
        }
        val initialHeight =
            composeRule
                .onNodeWithTag("inventorySearchContainer")
                .fetchSemanticsNode()
                .size.height
        composeRule.onNodeWithTag("inventorySearchInput").assertIsDisplayed().performTextInput("tao")
        composeRule.onNodeWithTag("inventorySearchInput").assertTextEquals("tao")
        val afterInputHeight =
            composeRule
                .onNodeWithTag("inventorySearchContainer")
                .fetchSemanticsNode()
                .size.height
        assertEquals(initialHeight, afterInputHeight)
        restoration.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag("inventorySearchInput").assertIsDisplayed().assertTextEquals("tao")
    }

    @Test
    fun retainedQueryIsVisibleAndClearButtonClearsIt() {
        val state = mutableStateOf(content("sua"))
        composeRule.setContent {
            FridgeWiseTheme {
                InventoryScreen(
                    state = state.value,
                    onRefresh = {},
                    onFilterSelected = {},
                    onQueryChange = { state.value = state.value.copy(query = it) },
                )
            }
        }
        composeRule.onNodeWithTag("inventorySearchInput").assertIsDisplayed().assertTextEquals("sua")
        composeRule.onNodeWithContentDescription("Xóa nội dung tìm kiếm").performClick()
        composeRule.onNodeWithTag("inventorySearchInput").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals("", state.value.query) }
    }

    @Test
    fun expiredSessionOffersSignInInsteadOfRetry() {
        var signIns = 0
        var refreshes = 0
        composeRule.setContent {
            FridgeWiseTheme {
                InventoryScreen(
                    state = InventoryUiState.Error("Phiên đăng nhập đã hết hạn", requiresSignIn = true),
                    onRefresh = { refreshes++ },
                    onFilterSelected = {},
                    onQueryChange = {},
                    onSignInAgain = { signIns++ },
                )
            }
        }
        composeRule.onNodeWithText("Đăng nhập lại").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(1, signIns)
            assertEquals(0, refreshes)
        }
    }

    @Test
    fun actionsRowAndGridCardsRenderWithoutSummaryMetaAndTriggerCallbacks() {
        val today = LocalDate.of(2026, 11, 28)
        val foods =
            listOf(
                InventoryFood(
                    id = "f_milk",
                    fridgeId = "f1",
                    name = "Sữa tươi",
                    rawName = null,
                    quantity = 2.0,
                    unit = "hộp",
                    expiryDate = today.plusDays(5),
                    category = "Sữa & phô mai",
                ),
                InventoryFood(
                    id = "f_rice",
                    fridgeId = "f1",
                    name = "Gạo thơm",
                    rawName = null,
                    quantity = 1.5,
                    unit = "kg",
                    expiryDate = null,
                    category = "Khác",
                ),
            )
        val state =
            InventoryUiState.Content(
                dashboard =
                    InventoryDashboard(
                        fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                        summary = InventorySummary(2, 2, 0, 0, 0, today, 3),
                        foods = foods,
                    ),
            )
        var openedFoodId: String? = null

        composeRule.setContent {
            FridgeWiseTheme {
                InventoryScreen(
                    state = state,
                    onRefresh = {},
                    onFilterSelected = {},
                    onQueryChange = {},
                    onOpenFood = { openedFoodId = it },
                )
            }
        }

        composeRule.onNodeWithText("Tổng 2 món", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("ngưỡng 3 ngày", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Danh mục nguyên liệu").assertDoesNotExist()
        composeRule.onNodeWithText("Thêm thực phẩm").assertDoesNotExist()

        composeRule.onNodeWithTag("inventoryFood_f_milk").assertIsDisplayed()
        composeRule.onNodeWithTag("expiryRibbon_f_milk").assertIsDisplayed()
        composeRule.onNodeWithText("Hết hạn trong 5 ngày").assertIsDisplayed()
        composeRule.onNodeWithTag("inventoryFood_f_milk").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, ExpiryRibbonTier.YELLOW),
        )
        composeRule.onNodeWithTag("inventoryFood_f_milk").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, false),
        )
        composeRule.onNodeWithText("Sữa tươi").assertIsDisplayed()
        composeRule.onNodeWithText("2 hộp").assertIsDisplayed()
        composeRule.onNodeWithText("HSD: 03/12/2026").assertIsDisplayed()

        composeRule.onNodeWithTag("inventoryFood_f_rice").assertIsDisplayed()
        composeRule.onNodeWithTag("expiryRibbon_f_rice").assertDoesNotExist()
        composeRule.onNodeWithTag("inventoryFood_f_rice").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, null),
        )
        composeRule.onNodeWithTag("inventoryFood_f_rice").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, false),
        )
        composeRule.onNodeWithText("Gạo thơm").assertIsDisplayed()
        composeRule.onNodeWithText("1.5 kg").assertIsDisplayed()
        composeRule.onNodeWithText("Không có hạn").assertIsDisplayed()

        composeRule.onNodeWithTag("inventoryFood_f_milk").performClick()

        composeRule.runOnIdle {
            assertEquals("f_milk", openedFoodId)
        }
    }

    @Test
    fun allTwelveCategoriesRenderEvenWhenFridgeIsEmpty() {
        var selectedCategory: String? = null
        composeRule.setContent {
            FridgeWiseTheme {
                InventoryScreen(
                    state = content(),
                    onRefresh = {},
                    onFilterSelected = {},
                    onQueryChange = {},
                    onCategorySelected = { selectedCategory = it },
                )
            }
        }

        composeRule.onNodeWithTag("inventoryCategoryList").assertIsDisplayed()
        InventoryCategoryIcons.STANDARD_CATEGORIES.forEach { category ->
            composeRule
                .onNodeWithTag("inventoryCategoryList")
                .performScrollToNode(hasTestTag("inventoryCategory_$category"))
            composeRule.onNodeWithTag("inventoryCategory_$category").assertIsDisplayed()
        }

        composeRule.onNodeWithTag("inventoryCategory_Khác").performClick()
        composeRule.runOnIdle { assertEquals("Khác", selectedCategory) }
    }

    @Test
    fun expiryWarningRibbonsMatchTiersAndShakeRules() {
        val today = LocalDate.of(2026, 11, 28)
        val foods =
            listOf(
                foodItem(id = "d8", name = "Cà rốt", expiry = today.plusDays(8)),
                foodItem(id = "d3", name = "Thịt bò", expiry = today.plusDays(3)),
                foodItem(id = "d2", name = "Cá hồi", expiry = today.plusDays(2)),
                foodItem(id = "d1", name = "Sữa chua", expiry = today.plusDays(1)),
                foodItem(id = "d0", name = "Rau cải", expiry = today),
                foodItem(id = "dm1", name = "Nấm kim châm", expiry = today.minusDays(1)),
            )
        val state =
            InventoryUiState.Content(
                dashboard =
                    InventoryDashboard(
                        fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                        summary = InventorySummary(foods.size, 1, 1, 3, 1, today, 3),
                        foods = foods,
                    ),
            )

        composeRule.setContent {
            FridgeWiseTheme {
                InventoryScreen(
                    state = state,
                    onRefresh = {},
                    onFilterSelected = {},
                    onQueryChange = {},
                )
            }
        }

        // > 7 days: no ribbon, no shake
        composeRule.onNodeWithTag("inventoryList").performScrollToNode(hasTestTag("inventoryFood_d8"))
        composeRule.onNodeWithTag("inventoryFood_d8").assertIsDisplayed()
        composeRule.onNodeWithTag("expiryRibbon_d8").assertDoesNotExist()
        composeRule.onNodeWithTag("inventoryFood_d8").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, null),
        )
        composeRule.onNodeWithTag("inventoryFood_d8").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, false),
        )

        // 2-3 days: orange ribbon, no shake
        composeRule.onNodeWithTag("inventoryList").performScrollToNode(hasTestTag("inventoryFood_d3"))
        composeRule.onNodeWithTag("expiryRibbon_d3").assertIsDisplayed()
        composeRule.onNodeWithText("Hết hạn trong 3 ngày").assertIsDisplayed()
        composeRule.onNodeWithTag("inventoryFood_d3").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, ExpiryRibbonTier.ORANGE),
        )
        composeRule.onNodeWithTag("inventoryFood_d3").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, false),
        )

        composeRule.onNodeWithTag("inventoryList").performScrollToNode(hasTestTag("inventoryFood_d2"))
        composeRule.onNodeWithTag("expiryRibbon_d2").assertIsDisplayed()
        composeRule.onNodeWithText("Hết hạn trong 2 ngày").assertIsDisplayed()
        composeRule.onNodeWithTag("inventoryFood_d2").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, ExpiryRibbonTier.ORANGE),
        )
        composeRule.onNodeWithTag("inventoryFood_d2").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, false),
        )

        // 1 day: urgent red ribbon + shake
        composeRule.onNodeWithTag("inventoryList").performScrollToNode(hasTestTag("inventoryFood_d1"))
        composeRule.onNodeWithTag("expiryRibbon_d1").assertIsDisplayed()
        composeRule.onNodeWithText("Hết hạn trong 1 ngày").assertIsDisplayed()
        composeRule.onNodeWithTag("inventoryFood_d1").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, ExpiryRibbonTier.RED_URGENT),
        )
        composeRule.onNodeWithTag("inventoryFood_d1").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, true),
        )

        // 0 days: today red ribbon + shake
        composeRule.onNodeWithTag("inventoryList").performScrollToNode(hasTestTag("inventoryFood_d0"))
        composeRule.onNodeWithTag("expiryRibbon_d0").assertIsDisplayed()
        composeRule.onNodeWithText("Hết hạn hôm nay").assertIsDisplayed()
        composeRule.onNodeWithTag("inventoryFood_d0").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, ExpiryRibbonTier.RED_URGENT),
        )
        composeRule.onNodeWithTag("inventoryFood_d0").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, true),
        )

        // < 0 days: expired dark red ribbon, no shake
        composeRule.onNodeWithTag("inventoryList").performScrollToNode(hasTestTag("inventoryFood_dm1"))
        composeRule.onNodeWithTag("expiryRibbon_dm1").assertIsDisplayed()
        composeRule.onNodeWithText("Đã quá hạn").assertIsDisplayed()
        composeRule.onNodeWithTag("inventoryFood_dm1").assert(
            SemanticsMatcher.expectValue(ExpiryRibbonTierKey, ExpiryRibbonTier.RED_EXPIRED),
        )
        composeRule.onNodeWithTag("inventoryFood_dm1").assert(
            SemanticsMatcher.expectValue(ExpiryShakeActiveKey, false),
        )
    }

    private fun foodItem(
        id: String,
        name: String,
        expiry: LocalDate?,
    ) = InventoryFood(
        id = id,
        fridgeId = "f1",
        name = name,
        rawName = null,
        quantity = 1.0,
        unit = "gói",
        expiryDate = expiry,
        category = "Khác",
    )
}
