package com.fridgewise.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.detail.PantryState
import com.fridgewise.app.feature.recipe.detail.PantryTab
import com.fridgewise.app.feature.recipe.detail.RecipeDetailScreen
import com.fridgewise.app.feature.recipe.detail.RecipeDetailUiState
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailabilityItem
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RecipeDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun sampleRecipe(
        videoUrl: String? = "https://www.youtube.com/watch?v=demo123",
        preparation: String = "Làm sạch cá, khứa nhẹ hai mặt.",
        servingText: String = "Dùng nóng với cơm trắng và rau sống.",
        servings: Int = 4,
        timeMinutes: Int = 25,
        difficulty: String? = "Dễ",
    ) = Recipe(
        id = "detail-1",
        name = "Cá kho tộ",
        category = "Cá",
        cookingMethod = "Kho",
        description = "Món ăn dân dã đậm đà hương vị miền Nam.",
        servings = servings,
        cookingTimeMinutes = timeMinutes,
        difficulty = difficulty,
        videoUrl = videoUrl,
        preparation = preparation,
        instructions =
            listOf(
                "Ướp cá với nước mắm, tiêu và hành tím trong 15 phút.",
                "Kho lửa nhỏ đến khi nước sốt sánh lại.",
            ),
        servingText = servingText,
        ingredientItems =
            listOf(
                RecipeIngredientItem(
                    id = "ing-1",
                    name = "Cá lóc",
                    quantityText = "500",
                    unitText = "g",
                    isEstimate = false,
                    sortOrder = 1,
                ),
                RecipeIngredientItem(
                    id = "ing-2",
                    name = "Tiêu xay",
                    quantityText = null,
                    unitText = null,
                    isEstimate = true,
                    sortOrder = 2,
                ),
            ),
    )

    @Test
    fun rendersFullRecipeDetailWithTableIngredientsPrepInstructionsAndVideo() {
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state =
                        RecipeDetailUiState.Content(
                            recipe = sampleRecipe(),
                            isFavorite = false,
                        ),
                    onBack = {},
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = {},
                )
            }
        }

        composeRule.onNodeWithText("Cá kho tộ").assertIsDisplayed()
        composeRule.onNodeWithText("Cá").assertIsDisplayed()
        composeRule.onNodeWithText("Kho").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeDetailWatchVideo").assertIsDisplayed()
        composeRule.onNodeWithText("4 người").assertIsDisplayed()
        composeRule.onNodeWithText("25 phút").assertIsDisplayed()
        composeRule.onNodeWithText("Dễ").assertIsDisplayed()
        composeRule.onNodeWithText("Nguyên liệu").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cá lóc").assertIsDisplayed()
        composeRule.onNodeWithText("500 g").assertIsDisplayed()
        composeRule.onNodeWithText("Vừa đủ").assertIsDisplayed()
        composeRule.onNodeWithText("Sơ chế").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hướng dẫn").performScrollTo().assertIsDisplayed()
        composeRule
            .onNodeWithText("Ướp cá với nước mắm, tiêu và hành tím trong 15 phút.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Thưởng thức").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Dùng nóng với cơm trắng và rau sống.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun hidesOptionalSectionsAndVideoWhenAbsent() {
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state =
                        RecipeDetailUiState.Content(
                            recipe =
                                sampleRecipe(
                                    videoUrl = null,
                                    preparation = "",
                                    servingText = "",
                                    servings = 0,
                                    timeMinutes = 0,
                                    difficulty = null,
                                ),
                        ),
                    onBack = {},
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = {},
                )
            }
        }

        composeRule.onNodeWithTag("recipeDetailWatchVideo").assertDoesNotExist()
        composeRule.onNodeWithText("Sơ chế").assertDoesNotExist()
        composeRule.onNodeWithText("Thưởng thức").assertDoesNotExist()
    }

    @Test
    fun triggersCallbacksForBackFavoriteIngredientAndStep() {
        var backClicks = 0
        var favoriteClicks = 0
        val toggledIngredients = mutableListOf<String>()
        val toggledSteps = mutableListOf<Int>()

        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state =
                        RecipeDetailUiState.Content(
                            recipe = sampleRecipe(),
                            isFavorite = true,
                        ),
                    onBack = { backClicks++ },
                    onRetry = {},
                    onToggleFavorite = { favoriteClicks++ },
                    onToggleIngredient = { toggledIngredients += it },
                    onToggleStep = { toggledSteps += it },
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = {},
                )
            }
        }

        composeRule.onNodeWithTag("recipeDetailBack").performClick()
        composeRule.onNodeWithContentDescription("Bỏ khỏi yêu thích").performClick()
        composeRule.onNodeWithText("Cá lóc").performScrollTo().performClick()
        composeRule
            .onNodeWithText("Ướp cá với nước mắm, tiêu và hành tím trong 15 phút.")
            .performScrollTo()
            .performClick()

        assertEquals(1, backClicks)
        assertEquals(1, favoriteClicks)
        assertEquals(listOf("ing-1"), toggledIngredients)
        assertEquals(listOf(0), toggledSteps)
    }

    @Test
    fun errorStateDisplaysMessageAndRetriesOnClick() {
        var retries = 0
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state = RecipeDetailUiState.Error(UiText.Dynamic("Lỗi tải chi tiết")),
                    onBack = {},
                    onRetry = { retries++ },
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = {},
                )
            }
        }

        composeRule.onNodeWithText("Lỗi tải chi tiết").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun rendersCleanlyAtLargeFontScale() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
            ) {
                FridgeWiseTheme {
                    Box(modifier = Modifier.width(360.dp)) {
                        RecipeDetailScreen(
                            state = RecipeDetailUiState.Content(recipe = sampleRecipe()),
                            onBack = {},
                            onRetry = {},
                            onToggleFavorite = {},
                            onToggleIngredient = {},
                            onToggleStep = {},
                            onServingsChange = {},
                            onSelectTab = {},
                            onRetryPantry = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Cá kho tộ").assertIsDisplayed()
        composeRule.onNodeWithText("4 người").assertIsDisplayed()
        composeRule.onNodeWithText("25 phút").assertIsDisplayed()
    }

    @Test
    fun scrollingPastHeroRevealsTopBarTitleAfterLoadingTransition() {
        var uiState by mutableStateOf<RecipeDetailUiState>(RecipeDetailUiState.Loading)
        composeRule.setContent {
            FridgeWiseTheme {
                Box(modifier = Modifier.width(360.dp).height(480.dp)) {
                    RecipeDetailScreen(
                        state = uiState,
                        onBack = {},
                        onRetry = {},
                        onToggleFavorite = {},
                        onToggleIngredient = {},
                        onToggleStep = {},
                        onServingsChange = {},
                        onSelectTab = {},
                        onRetryPantry = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("recipeDetailTopBarTitle").assertDoesNotExist()
        uiState = RecipeDetailUiState.Content(recipe = sampleRecipe())
        composeRule.onNodeWithTag("recipeDetailTopBarTitle").assertDoesNotExist()
        composeRule.onNodeWithText("Thưởng thức").performScrollTo()
        composeRule.onNodeWithTag("recipeDetailTopBarTitle").assertIsDisplayed()
    }

    private fun pantryContent(
        pantry: PantryState = PantryState.Loading,
        selectedTab: PantryTab? = null,
        servings: Int? = 4,
    ) = RecipeDetailUiState.Content(
        recipe = sampleRecipe(),
        baseServings = if (servings != null) 4 else null,
        servings = servings,
        pantry = pantry,
        selectedTab = selectedTab,
    )

    private fun readyPantry() =
        PantryState.Ready(
            itemsById =
                mapOf(
                    "ing-1" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-1",
                            ingredientId = "food-1",
                            availability = IngredientAvailability.INSUFFICIENT,
                            requiredQtyBase = 500.0,
                            availableQtyBase = 200.0,
                            missingQtyBase = 300.0,
                            baseUnit = "g",
                        ),
                    "ing-2" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-2",
                            ingredientId = "food-2",
                            availability = IngredientAvailability.MISSING,
                            expiredInFridge = true,
                        ),
                ),
        )

    @Test
    fun rendersServingsStepperAndPantryTabsAndSwitchesBuckets() {
        var selected: PantryTab? = null
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state = pantryContent(pantry = readyPantry()),
                    onBack = {},
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = { selected = it },
                    onRetryPantry = {},
                )
            }
        }

        // Ready: header shows HAVE bucket / total; NEED tab shows prep-progress line.
        composeRule.onNodeWithTag("recipeIngredientsHeaderCounter").assertIsDisplayed()
        composeRule.onNodeWithText("Tủ đã có 0/2").assertIsDisplayed()

        composeRule.onNodeWithTag("recipeDetailServingsValue").assertIsDisplayed()
        composeRule.onNodeWithTag("recipePantryTabHave").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("recipePantryTabNeed").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeNeedPrepProgress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Đã chuẩn bị 0/2").assertIsDisplayed()

        // Default tab is NEED: both NEED ingredients visible, HAVE bucket empty message shown on switch.
        composeRule.onNodeWithText("Cá lóc").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeIngredientNote_ing-1").assertIsDisplayed()
        composeRule.onNodeWithTag("recipePantryTabHave").performClick()
        assertEquals(PantryTab.HAVE, selected)
    }

    @Test
    fun haveTabRowsShowNoTickAndNeedTabRowsAreTickable() {
        val mixedPantry =
            PantryState.Ready(
                itemsById =
                    mapOf(
                        "ing-1" to
                            IngredientAvailabilityItem(
                                recipeIngredientId = "ing-1",
                                ingredientId = "food-1",
                                availability = IngredientAvailability.AVAILABLE,
                            ),
                        "ing-2" to
                            IngredientAvailabilityItem(
                                recipeIngredientId = "ing-2",
                                ingredientId = "food-2",
                                availability = IngredientAvailability.MISSING,
                            ),
                    ),
            )
        val toggled = mutableListOf<String>()

        composeRule.setContent {
            var tab by remember { mutableStateOf(PantryTab.HAVE) }
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state = pantryContent(pantry = mixedPantry, selectedTab = tab),
                    onBack = {},
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = { toggled += it },
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = { tab = it },
                    onRetryPantry = {},
                )
            }
        }

        // HAVE tab: no tick button, row not clickable, header counts the HAVE bucket.
        composeRule.onNodeWithText("Cá lóc").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tủ đã có 1/2").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeIngredientTick_ing-1").assertDoesNotExist()
        composeRule.onNodeWithTag("recipeNeedPrepProgress").assertDoesNotExist()

        // NEED tab: tickable row with a prep-progress line.
        composeRule.onNodeWithTag("recipePantryTabNeed").performClick()
        composeRule.onNodeWithTag("recipeNeedPrepProgress").assertIsDisplayed()
        composeRule.onNodeWithText("Đã chuẩn bị 0/1").assertIsDisplayed()
        composeRule.onNodeWithText("Tiêu xay").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("recipeIngredientTick_ing-2").assertIsDisplayed()
        composeRule.onNodeWithText("Tiêu xay").performClick()
        assertEquals(listOf("ing-2"), toggled)
    }

    @Test
    fun pantryErrorShowsInlineRetry() {
        var retries = 0
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state =
                        pantryContent(
                            pantry = PantryState.Error(UiText.Dynamic("Không thể đối chiếu tủ lạnh.")),
                        ),
                    onBack = {},
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = { retries++ },
                )
            }
        }

        composeRule.onNodeWithText("Không thể đối chiếu tủ lạnh.").assertIsDisplayed()
        composeRule.onNodeWithTag("recipePantryRetry").performClick()
        assertEquals(1, retries)
        // All ingredients still render without tabs.
        composeRule.onNodeWithTag("recipePantryTabNeed").assertDoesNotExist()
        composeRule.onNodeWithText("Cá lóc").assertIsDisplayed()
    }

    @Test
    fun pantryLoadingShowsAllIngredientsWithoutTabs() {
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state = pantryContent(pantry = PantryState.Loading),
                    onBack = {},
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = {},
                )
            }
        }

        composeRule.onNodeWithText("Đang đối chiếu tủ lạnh…").assertIsDisplayed()
        composeRule.onNodeWithText("Đã chuẩn bị 0/2").assertIsDisplayed()
        composeRule.onNodeWithTag("recipePantryTabHave").assertDoesNotExist()
        composeRule.onNodeWithText("Cá lóc").assertIsDisplayed()
        composeRule.onNodeWithText("Tiêu xay").assertIsDisplayed()
    }

    @Test
    fun notFoundStateShowsMessageAndBackButton() {
        var backs = 0
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeDetailScreen(
                    state = RecipeDetailUiState.NotFound,
                    onBack = { backs++ },
                    onRetry = {},
                    onToggleFavorite = {},
                    onToggleIngredient = {},
                    onToggleStep = {},
                    onServingsChange = {},
                    onSelectTab = {},
                    onRetryPantry = {},
                )
            }
        }

        composeRule
            .onNodeWithText("Không tìm thấy công thức. Công thức có thể đã bị xóa.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("recipeDetailNotFound").performClick()
        assertEquals(1, backs)
    }
}
