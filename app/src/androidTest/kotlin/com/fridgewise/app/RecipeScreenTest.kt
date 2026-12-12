package com.fridgewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.RecipeScreen
import com.fridgewise.app.feature.recipe.RecipeUiState
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RecipeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun rendersRecipeContent() {
        composeRule.setContent {
            RecipeScreen(
                state =
                    RecipeUiState.Content(
                        recipes = listOf(Recipe(id = "1", name = "Gà nướng", cookingMethod = "Nướng")),
                        hasMore = false,
                    ),
                query = "",
                selectedMethod = RecipeCookingMethods.ALL,
                onQueryChange = {},
                onMethodSelected = {},
                onLoadMore = {},
                onRetry = {},
                onRetryLoadMore = {},
            )
        }

        composeRule.onNodeWithText("Gà nướng").assertIsDisplayed()
        composeRule.onAllNodesWithText("Nướng").assertCountEquals(1)
    }

    @Test
    fun rendersEmptyState() {
        composeRule.setContent {
            RecipeScreen(
                state = RecipeUiState.Empty("không tồn tại"),
                query = "không tồn tại",
                selectedMethod = RecipeCookingMethods.ALL,
                onQueryChange = {},
                onMethodSelected = {},
                onLoadMore = {},
                onRetry = {},
                onRetryLoadMore = {},
            )
        }

        composeRule
            .onNodeWithText("Không tìm thấy công thức cho \"không tồn tại\".")
            .assertIsDisplayed()
    }

    @Test
    fun unauthorizedSearchOffersSignInInsteadOfRetry() {
        var signIns = 0
        var retries = 0
        composeRule.setContent {
            RecipeScreen(
                state =
                    RecipeUiState.Error(
                        UiText.Resource(R.string.recipe_search_access_error),
                        requiresSignIn = true,
                    ),
                query = "",
                selectedMethod = RecipeCookingMethods.ALL,
                onQueryChange = {},
                onMethodSelected = {},
                onLoadMore = {},
                onRetry = { retries++ },
                onSignInAgain = { signIns++ },
            )
        }

        composeRule.onNodeWithText("Không thể truy cập công thức. Vui lòng đăng nhập lại.").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").assertDoesNotExist()
        composeRule.onNodeWithText("Đăng nhập lại").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(1, signIns)
            assertEquals(0, retries)
        }
    }

    @Test
    fun paginationErrorShowsMessageAndRetriesOnlyOnClick() {
        var retries = 0
        var automaticLoads = 0
        composeRule.setContent {
            RecipeScreen(
                state =
                    RecipeUiState.PaginationError(
                        recipes = listOf(Recipe(id = "1", name = "Cá kho")),
                        hasMore = true,
                        message = UiText.Dynamic("Không thể tải trang tiếp theo."),
                    ),
                query = "",
                selectedMethod = RecipeCookingMethods.ALL,
                onQueryChange = {},
                onMethodSelected = {},
                onLoadMore = { automaticLoads++ },
                onRetry = {},
                onRetryLoadMore = { retries++ },
            )
        }

        composeRule.onNodeWithText("Không thể tải trang tiếp theo.").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, automaticLoads) }
        composeRule.onNodeWithText("Thử tải thêm").performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun categoryBarRendersAllAndDynamicCategoriesAndInvokesCallback() {
        val selectedCategories = mutableListOf<String?>()
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes = listOf(Recipe(id = "1", name = "Gà quay", cookingMethod = "Quay/Rôti")),
                            hasMore = false,
                        ),
                    query = "",
                    selectedMethod = RecipeCookingMethods.ALL,
                    onQueryChange = {},
                    onMethodSelected = {},
                    onLoadMore = {},
                    onRetry = {},
                    categories =
                        listOf(
                            RecipeCategory("Thịt gà", 26, null, emptyList()),
                            RecipeCategory("Mực/Bạch tuộc", 21, null, emptyList()),
                        ),
                    selectedCategory = null,
                    totalCount = 218,
                    onCategorySelected = { selectedCategories += it },
                    isCategoriesVisible = true,
                )
            }
        }

        composeRule.onNodeWithText("218 món ăn").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeCategory_all").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeCategory_Thịt gà").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recipeCategory_Mực/Bạch tuộc").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeCategory_all").performClick()

        assertEquals(listOf("Thịt gà", null), selectedCategories)
    }

    @Test
    fun searchAndCategoryPanelsAreHiddenByDefaultAndVisibleWhenToggled() {
        var isSearchVisible by mutableStateOf(false)
        var isCategoriesVisible by mutableStateOf(false)
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes = listOf(Recipe(id = "1", name = "Gà nướng", cookingMethod = "Nướng")),
                            hasMore = false,
                        ),
                    query = "",
                    selectedMethod = RecipeCookingMethods.ALL,
                    onQueryChange = {},
                    onMethodSelected = {},
                    onLoadMore = {},
                    onRetry = {},
                    categories = listOf(RecipeCategory("Thịt gà", 26, null, emptyList())),
                    isSearchVisible = isSearchVisible,
                    isCategoriesVisible = isCategoriesVisible,
                )
            }
        }

        composeRule.onNodeWithTag("recipeCategoryBar").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeSearchField").assertDoesNotExist()

        isSearchVisible = true
        composeRule.onNodeWithTag("recipeSearchField").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeSearchInput").assertIsFocused()
        composeRule.onNodeWithTag("recipeCategoryBar").assertDoesNotExist()

        isCategoriesVisible = true
        composeRule.onNodeWithTag("recipeCategoryBar").assertIsDisplayed()
    }

    @Test
    fun activeHiddenCategoryAndQueryChipsClearOnClick() {
        val selectedCategories = mutableListOf<String?>()
        val queries = mutableListOf<String>()
        var categoriesVisible by mutableStateOf(false)
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes = listOf(Recipe(id = "1", name = "Gà nướng sả", cookingMethod = "Nướng")),
                            hasMore = false,
                        ),
                    query = "gà",
                    selectedMethod = RecipeCookingMethods.ALL,
                    onQueryChange = { queries += it },
                    onMethodSelected = {},
                    onLoadMore = {},
                    onRetry = {},
                    selectedCategory = "Thịt gà",
                    totalCount = 4,
                    onCategorySelected = { selectedCategories += it },
                    isSearchVisible = false,
                    isCategoriesVisible = categoriesVisible,
                )
            }
        }

        composeRule.onNodeWithTag("recipeActiveCategoryChip").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recipeActiveQueryChip").assertIsDisplayed().performClick()

        categoriesVisible = true
        composeRule.onNodeWithTag("recipeActiveCategoryChip").assertDoesNotExist()

        assertEquals(listOf<String?>(null), selectedCategories)
        assertEquals(listOf(""), queries)
    }

    @Test
    fun viewModeToggleSwitchesBetweenShowcaseAndGridView() {
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes =
                                listOf(
                                    Recipe(
                                        id = "1",
                                        name = "Cá kho tộ",
                                        cookingMethod = "Kho",
                                        servings = 4,
                                        cookingTimeMinutes = 25,
                                        difficulty = "Dễ",
                                    ),
                                ),
                            hasMore = false,
                        ),
                    query = "",
                    selectedMethod = RecipeCookingMethods.ALL,
                    onQueryChange = {},
                    onMethodSelected = {},
                    onLoadMore = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithTag("recipeShowcaseList").assertIsDisplayed()
        composeRule.onNodeWithText("4 người").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeViewModeToggle").performClick()

        composeRule.onNodeWithTag("recipeGridList").assertIsDisplayed()
        composeRule.onNodeWithText("Cá kho tộ").assertIsDisplayed()

        composeRule.onNodeWithTag("recipeViewModeToggle").performClick()
        composeRule.onNodeWithTag("recipeShowcaseList").assertIsDisplayed()
    }

    @Test
    fun methodFilterButtonOpensBottomSheetAndSelectsMethod() {
        val selectedMethods = mutableListOf<String>()
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes = listOf(Recipe(id = "1", name = "Thịt kho tàu", cookingMethod = "Kho")),
                            hasMore = false,
                        ),
                    query = "",
                    selectedMethod = RecipeCookingMethods.ALL,
                    onQueryChange = {},
                    onMethodSelected = { selectedMethods += it },
                    onLoadMore = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithTag("recipeMethodFilterBtn").performClick()
        composeRule.onNodeWithText("Lọc theo cách nấu").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeMethodSheetChip_Kho").performClick()

        assertEquals(listOf("Kho"), selectedMethods)
    }

    @Test
    fun activeMethodChipAndRecipeCardClickInvokeCallbacks() {
        val selectedMethods = mutableListOf<String>()
        val clickedRecipes = mutableListOf<String>()
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes = listOf(Recipe(id = "r-10", name = "Gà nướng sả", cookingMethod = "Nướng")),
                            hasMore = false,
                        ),
                    query = "",
                    selectedMethod = "Nướng",
                    onQueryChange = {},
                    onMethodSelected = { selectedMethods += it },
                    onLoadMore = {},
                    onRetry = {},
                    selectedCategory = "Thịt gà",
                    totalCount = 5,
                    onRecipeClick = { clickedRecipes += it },
                )
            }
        }

        composeRule.onNodeWithText("5 món Thịt gà").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeActiveMethodChip").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Gà nướng sả").performClick()

        assertEquals(listOf(RecipeCookingMethods.ALL), selectedMethods)
        assertEquals(listOf("r-10"), clickedRecipes)
    }

    @Test
    fun searchBarImeSubmitClearAndClosedQueryChipWork() {
        var query by mutableStateOf("")
        var isSearchVisible by mutableStateOf(true)
        var searchSubmittedCount = 0

        composeRule.setContent {
            FridgeWiseTheme {
                RecipeScreen(
                    state =
                        RecipeUiState.Content(
                            recipes = listOf(Recipe(id = "r-1", name = "Gà kho gừng", cookingMethod = "Kho")),
                            hasMore = false,
                        ),
                    query = query,
                    selectedMethod = RecipeCookingMethods.ALL,
                    onQueryChange = { query = it },
                    onMethodSelected = {},
                    onLoadMore = {},
                    onRetry = {},
                    onSearch = { searchSubmittedCount++ },
                    isSearchVisible = isSearchVisible,
                )
            }
        }

        composeRule.onNodeWithTag("recipeSearchInput").performTextInput("ga")
        composeRule.runOnIdle { assertEquals("ga", query) }
        composeRule.onNodeWithContentDescription("Xóa nội dung tìm kiếm").performClick()
        composeRule.runOnIdle { assertEquals("", query) }

        composeRule.onNodeWithTag("recipeSearchInput").performTextInput("nuong")
        composeRule.runOnIdle { assertEquals("nuong", query) }

        composeRule.onNodeWithTag("recipeSearchInput").performImeAction()
        composeRule.runOnIdle { assertEquals(1, searchSubmittedCount) }

        isSearchVisible = false
        composeRule.onNodeWithTag("recipeActiveQueryChip").assertIsDisplayed()
        composeRule.onNodeWithText("Tìm: \"nuong\"").assertIsDisplayed()

        composeRule.onNodeWithTag("recipeActiveQueryChip").performClick()
        composeRule.runOnIdle { assertEquals("", query) }
        composeRule.onNodeWithTag("recipeActiveQueryChip").assertDoesNotExist()
    }
}
