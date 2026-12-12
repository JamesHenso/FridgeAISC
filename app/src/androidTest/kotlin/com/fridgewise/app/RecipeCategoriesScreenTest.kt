package com.fridgewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.fridgewise.app.feature.recipe.categories.CategoryRecipesScreen
import com.fridgewise.app.feature.recipe.categories.CategoryRecipesUiState
import com.fridgewise.app.feature.recipe.categories.ListStatus
import com.fridgewise.app.feature.recipe.categories.RecipeCategoriesScreen
import com.fridgewise.app.feature.recipe.categories.RecipeCategoriesUiState
import com.fridgewise.app.feature.recipe.domain.model.MethodCount
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** FW-F20-B screen tests (stateless screens; data via fake UiState). */
class RecipeCategoriesScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val categories =
        listOf(
            RecipeCategory("Thịt gà", 26, null, listOf(MethodCount("Chiên", 7))),
            RecipeCategory("Mực/Bạch tuộc", 21, null, emptyList()),
        )

    @Test
    fun categories_renderCountsAndOpenOnTap() {
        var opened: RecipeCategory? = null
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeCategoriesScreen(
                    state = RecipeCategoriesUiState.Content(categories),
                    onOpenCategory = { opened = it },
                    onRetry = {},
                    onRefresh = {},
                    onSignInAgain = {},
                )
            }
        }

        composeRule.onNodeWithText("Danh mục món ăn").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Thịt gà, 26 món").assertIsDisplayed().performClick()
        assertEquals("Thịt gà", opened?.name)
    }

    @Test
    fun categories_errorRetries_andUnauthorizedOffersSignIn() {
        var retries = 0
        var signIns = 0
        var state: RecipeCategoriesUiState by mutableStateOf(
            RecipeCategoriesUiState.Error("Không tải được danh mục. Thử lại."),
        )
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeCategoriesScreen(
                    state,
                    {},
                    onRetry = { retries++ },
                    onRefresh = {},
                    onSignInAgain = { signIns++ },
                )
            }
        }

        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)

        state = RecipeCategoriesUiState.Error("Phiên đăng nhập đã hết hạn.", requiresSignIn = true)
        composeRule.onNodeWithText("Đăng nhập lại").performClick()
        assertEquals(1, signIns)
    }

    @Test
    fun categoryRecipes_chipsListAndEmptyFilter() {
        var selected: String? = "unset"
        var cleared = 0
        var state by mutableStateOf(
            CategoryRecipesUiState(
                category = "Thịt gà",
                methods = listOf(MethodCount("Chiên", 7), MethodCount("Nướng", 5)),
                recipes =
                    listOf(
                        Recipe(id = "1", name = "Gà chiên nước mắm", cookingMethod = "Chiên", cookingTimeMinutes = 30),
                    ),
                total = 26,
                status = ListStatus.Idle,
            ),
        )
        composeRule.setContent {
            FridgeWiseTheme {
                CategoryRecipesScreen(
                    state = state,
                    onMethodSelected = { selected = it },
                    onClearFilter = { cleared++ },
                    onRetry = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onSignInAgain = {},
                )
            }
        }

        composeRule.onNodeWithText("26 món").assertIsDisplayed()
        composeRule.onNodeWithText("Gà chiên nước mắm").assertIsDisplayed()
        composeRule.onNodeWithText("Tất cả").assertIsSelected()
        composeRule.onNodeWithText("Nướng · 5").performClick()
        assertEquals("Nướng", selected)

        state = state.copy(selectedMethod = "Nướng", recipes = emptyList(), total = 0, status = ListStatus.Empty)
        composeRule.onNodeWithText("Không có món phù hợp").assertIsDisplayed()
        composeRule.onNodeWithText("Bỏ lọc").performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun categoryRecipes_loadMoreErrorShowsRetry() {
        var retries = 0
        composeRule.setContent {
            FridgeWiseTheme {
                CategoryRecipesScreen(
                    state =
                        CategoryRecipesUiState(
                            category = "Cá",
                            recipes = listOf(Recipe(id = "1", name = "Cá kho tộ", cookingMethod = "Kho")),
                            total = 22,
                            status = ListStatus.LoadMoreError("Tải thêm thất bại."),
                        ),
                    onMethodSelected = {},
                    onClearFilter = {},
                    onRetry = {},
                    onLoadMore = {},
                    onRetryLoadMore = { retries++ },
                    onSignInAgain = {},
                )
            }
        }

        composeRule.onNodeWithTag("loadMoreError").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }
}
