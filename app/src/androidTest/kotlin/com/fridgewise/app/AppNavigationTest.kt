package com.fridgewise.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fridgewise.app.navigation.AccountDestination
import com.fridgewise.app.navigation.AuthNavHost
import com.fridgewise.app.navigation.MainScaffold
import com.fridgewise.app.navigation.MainTabsDestination
import com.fridgewise.app.navigation.RecipeDetailDestination
import com.fridgewise.app.navigation.RecipeTopBarState
import com.fridgewise.app.ui.components.TopLevelDestination
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** FW-PL-04: auth graph and main graph navigation with slot screens (no Hilt / network). */
class AppNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    @Serializable data object TestRecipeChildDestination

    @Test
    fun authGraph_signInToSignUp_andBack() {
        composeRule.setContent {
            FridgeWiseTheme {
                AuthNavHost(
                    signIn = { toSignUp, _ ->
                        Button(onClick = toSignUp) { Text("Go to Sign Up") }
                    },
                    forgotPassword = { _, back ->
                        Button(onClick = back) { Text("Forgot Password · Back") }
                    },
                    signUp = { back ->
                        Button(onClick = back) { Text("Sign Up · Back") }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Go to Sign Up").performClick()
        composeRule.onNodeWithText("Sign Up · Back").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Go to Sign Up").assertIsDisplayed()
    }

    @Test
    fun authGraph_signInToForgotPassword_prefillsEmail_andBack() {
        composeRule.setContent {
            FridgeWiseTheme {
                AuthNavHost(
                    signIn = { _, toForgot ->
                        Button(onClick = { toForgot("user@example.com") }) { Text("Forgot Password?") }
                    },
                    forgotPassword = { initialEmail, back ->
                        Button(onClick = back) { Text("Reset $initialEmail · Back") }
                    },
                    signUp = { back ->
                        Button(onClick = back) { Text("Sign Up · Back") }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Forgot Password?").performClick()
        composeRule.onNodeWithText("Reset user@example.com · Back").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Forgot Password?").assertIsDisplayed()
    }

    @Test
    fun mainGraph_defaultStart_entersMainTabsOnRecipes() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(accountEmail = "a@b.co", recipesHome = { Text("Recipes home") })
            }
        }

        composeRule.onNodeWithText("Recipes home").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertIsSelected()
    }

    @Test
    fun mainGraph_tabs_startsOnRecipes_switchesTabs_andRestoresRecipes() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = { Text("Recipes home") },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithText("Recipes home").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertIsSelected()

        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        composeRule.onNodeWithText("Sắp ra mắt").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).assertIsSelected()

        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).performClick()
        composeRule.onNodeWithText("Recipes home").assertIsDisplayed()
    }

    @Test
    fun mainGraph_nestedRecipeScreen_keepsRecipesTabSelected() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = { nav ->
                        Button(onClick = { nav.navigate(TestRecipeChildDestination) }) { Text("Mở danh mục") }
                    },
                    recipesGraph = { composable<TestRecipeChildDestination> { Text("Màn con của Công thức") } },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithText("Mở danh mục").performClick()
        composeRule.onNodeWithText("Màn con của Công thức").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertIsSelected()
    }

    @Test
    fun mainGraph_inventorySlot_andAccountGraph_coexistAfterReturningFromFridgeManagement() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = { Text("Recipes home") },
                    inventoryScreen = { onManageFridges ->
                        Button(onClick = onManageFridges) { Text("Inventory · Manage fridges") }
                    },
                    fridgesScreen = { onBack ->
                        Button(onClick = onBack) { Text("Fridges · Back") }
                    },
                    accountGraph = { composable<AccountDestination> { Text("Account hub") } },
                    startDestination = MainTabsDestination,
                )
            }
        }
        composeRule.onNodeWithTag(TopLevelDestination.INVENTORY.testTag).performClick()
        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertDoesNotExist()
        composeRule.onNodeWithText("Inventory · Manage fridges").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Fridges · Back").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Inventory · Manage fridges").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.INVENTORY.testTag).assertIsSelected()
        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        composeRule.onNodeWithTag("fwAccount").performClick()
        composeRule.onNodeWithText("Account hub").assertIsDisplayed()
    }

    @Test
    fun mainGraph_accountAvatar_opensAccountDestination() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = { Text("Recipes home") },
                    accountGraph = { composable<AccountDestination> { Text("Account hub") } },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        composeRule.onNodeWithTag("fwAccount").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Account hub").assertIsDisplayed()
    }

    @Test
    fun mainGraph_inventoryTab_hidesTopBarActionsAndPreservesTabStacks() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = { Text("Recipes home") },
                    inventoryScreen = { onManageFridges ->
                        Button(onClick = onManageFridges) { Text("Mở Quản lý tủ") }
                    },
                    fridgesScreen = { onBack ->
                        Button(onClick = onBack) { Text("Quay lại từ Quản lý tủ") }
                    },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithTag(TopLevelDestination.INVENTORY.testTag).performClick()
        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertDoesNotExist()
        composeRule.onNodeWithText("Mở Quản lý tủ").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Quay lại từ Quản lý tủ").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag(TopLevelDestination.INVENTORY.testTag).assertIsSelected()

        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        composeRule.onNodeWithTag("fwAccount").assertIsDisplayed()
        composeRule.onNodeWithText("Sắp ra mắt").assertIsDisplayed()

        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).performClick()
        composeRule.onNodeWithText("Recipes home").assertIsDisplayed()
    }

    @Test
    fun mainGraph_topBarStaysSingleLineWithoutOverlapAtLargeFontScale() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
            ) {
                FridgeWiseTheme {
                    Box(modifier = Modifier.width(384.dp)) {
                        MainScaffold(
                            accountEmail = "a@b.co",
                            recipesHome = { Text("Recipes home") },
                            fridgesScreen = { _ -> Text("Fridges") },
                            startDestination = MainTabsDestination,
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag(TopLevelDestination.INVENTORY.testTag).performClick()
        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertDoesNotExist()
        val inventoryWordmarkBounds =
            composeRule.onNodeWithContentDescription("FridgeWise").assertIsDisplayed().getUnclippedBoundsInRoot()
        val inventoryWordmarkHeight = inventoryWordmarkBounds.bottom - inventoryWordmarkBounds.top
        assertTrue(
            "Expected single-line wordmark height ($inventoryWordmarkHeight), not wrapped",
            inventoryWordmarkHeight <= 36.dp,
        )

        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        val minimalWordmarkBounds =
            composeRule.onNodeWithContentDescription("FridgeWise").assertIsDisplayed().getUnclippedBoundsInRoot()
        val accountBounds = composeRule.onNodeWithTag("fwAccount").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected account avatar (${accountBounds.left}) to sit to the right of wordmark (${minimalWordmarkBounds.right})",
            accountBounds.left >= minimalWordmarkBounds.right,
        )
        val minimalWordmarkHeight = minimalWordmarkBounds.bottom - minimalWordmarkBounds.top
        assertTrue(
            "Expected single-line wordmark height ($minimalWordmarkHeight), not wrapped",
            minimalWordmarkHeight <= 36.dp,
        )
    }

    @Test
    fun mainGraph_recipesTab_showsRecipeTopBarActionsAndHidesFridgeAndSignOut() {
        var searchVisible by mutableStateOf(false)
        var categoriesVisible by mutableStateOf(false)
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    fridgesScreen = { _ -> Text("Fridges") },
                    recipeTopBarState =
                        RecipeTopBarState(
                            isSearchVisible = searchVisible,
                            isCategoriesVisible = categoriesVisible,
                            onToggleSearch = { searchVisible = !searchVisible },
                            onToggleCategories = { categoriesVisible = !categoriesVisible },
                        ),
                    recipesHome = { Text("Recipes home") },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopSearchBtn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn").assertIsDisplayed().performClick()

        composeRule.runOnIdle {
            assertTrue(searchVisible)
            assertTrue(categoriesVisible)
        }
    }

    @Test
    fun mainGraph_otherTabsAndNestedRecipeChild_hideBothRecipesAndInventoryTopBarActions() {
        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    fridgesScreen = { _ -> Text("Fridges") },
                    recipesHome = { nav ->
                        Button(onClick = { nav.navigate(TestRecipeChildDestination) }) { Text("Mở con") }
                    },
                    recipesGraph = {
                        composable<TestRecipeChildDestination> { Text("Màn con") }
                    },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithTag(TopLevelDestination.FAVORITES.testTag).performClick()
        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopSearchBtn").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn").assertDoesNotExist()

        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeTopSearchBtn").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn").assertDoesNotExist()

        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).performClick()
        composeRule.onNodeWithText("Mở con").performClick()
        composeRule.onNodeWithText("Màn con").assertIsDisplayed()
        composeRule.onNodeWithTag("fwFridges").assertDoesNotExist()
        composeRule.onNodeWithTag("fwAccount").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeTopSearchBtn").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn").assertDoesNotExist()
    }

    @Test
    fun mainGraph_recipeDetailDestination_opensFullScreenAndPreservesTabsOnBack() {
        composeRule.setContent {
            val rootNavController = rememberNavController()
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = {
                        Button(
                            onClick = { rootNavController.navigate(RecipeDetailDestination("recipe-42")) },
                        ) { Text("Mở món 42") }
                    },
                    recipeDetailScreen = { recipeId, onBack ->
                        Button(onClick = onBack) { Text("Chi tiết $recipeId · Quay lại") }
                    },
                    rootNavController = rootNavController,
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithText("Mở món 42").performClick()
        composeRule.onNodeWithText("Chi tiết recipe-42 · Quay lại").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertDoesNotExist()

        composeRule.onNodeWithText("Chi tiết recipe-42 · Quay lại").performClick()
        composeRule.onNodeWithText("Mở món 42").assertIsDisplayed()
        composeRule.onNodeWithTag(TopLevelDestination.RECIPES.testTag).assertIsSelected()
    }

    @Test
    fun mainGraph_recipesTopBar_showsEmeraldBadgeOnlyWhenPanelClosedAndFilterActive() {
        var searchVisible by mutableStateOf(false)
        var categoriesVisible by mutableStateOf(false)
        var hasActiveSearch by mutableStateOf(true)
        var hasActiveCategory by mutableStateOf(true)

        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipeTopBarState =
                        RecipeTopBarState(
                            isSearchVisible = searchVisible,
                            isCategoriesVisible = categoriesVisible,
                            hasActiveSearchQuery = hasActiveSearch,
                            hasActiveCategory = hasActiveCategory,
                            onToggleSearch = { searchVisible = !searchVisible },
                            onToggleCategories = { categoriesVisible = !categoriesVisible },
                        ),
                    recipesHome = { Text("Recipes home") },
                    startDestination = MainTabsDestination,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Tìm kiếm công thức").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Danh mục món ăn").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeTopSearchBtn_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn_badge", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("recipeTopSearchBtn").performClick()
        composeRule.onNodeWithContentDescription("Đóng tìm kiếm").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeTopSearchBtn_badge", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn_badge", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("recipeTopCategoriesBtn").performClick()
        composeRule.onNodeWithContentDescription("Đóng danh mục").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn_badge", useUnmergedTree = true).assertDoesNotExist()

        hasActiveSearch = false
        hasActiveCategory = false
        composeRule.onNodeWithTag("recipeTopSearchBtn").performClick()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn").performClick()
        composeRule.onNodeWithTag("recipeTopSearchBtn_badge", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("recipeTopCategoriesBtn_badge", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun mainGraph_updatedAccountGraphInvokesLatestLambda() {
        var useLatest by mutableStateOf(false)

        composeRule.setContent {
            FridgeWiseTheme {
                MainScaffold(
                    accountEmail = "a@b.co",
                    recipesHome = { Text("Recipes home") },
                    accountGraph = {
                        composable<AccountDestination> {
                            Text(if (useLatest) "Latest account" else "Stale account")
                        }
                    },
                    startDestination = MainTabsDestination,
                )
            }
        }

        useLatest = true
        composeRule.onNodeWithTag(TopLevelDestination.REPORT.testTag).performClick()
        composeRule.onNodeWithTag("fwAccount").performClick()
        composeRule.onNodeWithText("Latest account").assertIsDisplayed()
    }
}
