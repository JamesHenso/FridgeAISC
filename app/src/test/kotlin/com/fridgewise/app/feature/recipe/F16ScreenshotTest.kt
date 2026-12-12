package com.fridgewise.app.feature.recipe

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class F16ScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private companion object {
        const val OUTPUT_DIR = "f16"
    }

    private fun outputFile(name: String): String {
        val root =
            generateSequence(File("").absoluteFile) { it.parentFile }
                .first { File(it, "settings.gradle.kts").exists() }
        val dir = File(root, "app/build/outputs/f16-screenshots/$OUTPUT_DIR")
        dir.mkdirs()
        return File(dir, "$name.png").absolutePath
    }

    private fun detail(state: RecipeDetailUiState) {
        composeRule.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    RecipeDetailScreen(
                        state = state,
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

    private fun sampleRecipe() =
        Recipe(
            id = "f16-detail",
            name = "Cá hồi áp chảo sốt bơ chanh",
            category = "Cá",
            cookingMethod = "Áp chảo",
            description = "Miếng cá hồi da giòn tan kết hợp sốt bơ chanh thơm dịu.",
            servings = 2,
            cookingTimeMinutes = 25,
            difficulty = "Dễ",
            videoUrl = null,
            preparation = "Thấm khô phi lê cá hồi, rắc nhẹ muối tiêu lên hai mặt.",
            instructions =
                listOf(
                    "Làm nóng chảo với dầu ô liu ở lửa vừa.",
                    "Áp chảo mặt da trước 4 phút đến khi vàng giòn.",
                ),
            servingText = "Thưởng thức nóng kèm măng tây nướng.",
            ingredientItems =
                listOf(
                    RecipeIngredientItem(
                        id = "ing-1",
                        name = "Phi lê cá hồi",
                        quantityText = "300",
                        quantityNum = 300.0,
                        unitText = "g",
                        isEstimate = false,
                        sortOrder = 1,
                    ),
                    RecipeIngredientItem(
                        id = "ing-2",
                        name = "Bơ lạt",
                        quantityText = "20",
                        quantityNum = 20.0,
                        unitText = "g",
                        isEstimate = false,
                        sortOrder = 2,
                    ),
                    RecipeIngredientItem(
                        id = "ing-3",
                        name = "Chanh tươi",
                        quantityText = "1",
                        quantityNum = 1.0,
                        unitText = "quả",
                        isEstimate = false,
                        sortOrder = 3,
                    ),
                    RecipeIngredientItem(
                        id = "ing-4",
                        name = "Tiêu đen",
                        quantityText = null,
                        quantityNum = null,
                        unitText = null,
                        isEstimate = true,
                        sortOrder = 4,
                    ),
                    RecipeIngredientItem(
                        id = "ing-5",
                        name = "Thì là",
                        quantityText = "1 bó",
                        quantityNum = null,
                        unitText = null,
                        isEstimate = false,
                        sortOrder = 5,
                    ),
                ),
        )

    private fun readyPantry(isRefreshing: Boolean = false) =
        PantryState.Ready(
            itemsById =
                mapOf(
                    "ing-1" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-1",
                            ingredientId = "food-1",
                            availability = IngredientAvailability.AVAILABLE,
                            requiredQtyBase = 300.0,
                            availableQtyBase = 500.0,
                            missingQtyBase = 0.0,
                            baseUnit = "g",
                        ),
                    "ing-2" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-2",
                            ingredientId = "food-2",
                            availability = IngredientAvailability.INSUFFICIENT,
                            requiredQtyBase = 20.0,
                            availableQtyBase = 10.0,
                            missingQtyBase = 10.0,
                            baseUnit = "g",
                        ),
                    "ing-3" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-3",
                            ingredientId = "food-3",
                            availability = IngredientAvailability.MISSING,
                            expiredInFridge = true,
                        ),
                    "ing-4" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-4",
                            ingredientId = "food-4",
                            availability = IngredientAvailability.AVAILABLE,
                        ),
                    "ing-5" to
                        IngredientAvailabilityItem(
                            recipeIngredientId = "ing-5",
                            ingredientId = "food-5",
                            availability = IngredientAvailability.POSSIBLY_AVAILABLE,
                        ),
                ),
            isRefreshing = isRefreshing,
        )

    private fun content(
        pantry: PantryState,
        selectedTab: PantryTab? = null,
        servings: Int? = 2,
    ) = RecipeDetailUiState.Content(
        recipe = sampleRecipe(),
        isFavorite = true,
        checkedIngredientIds = setOf("ing-1"),
        completedStepIndices = setOf(0),
        baseServings = 2,
        servings = servings,
        pantry = pantry,
        selectedTab = selectedTab,
    )

    @Test
    fun ready_need_tab() {
        detail(content(pantry = readyPantry(), selectedTab = PantryTab.NEED))
        composeRule.onRoot().captureRoboImage(outputFile("ready_need_tab"))
    }

    @Test
    fun ready_have_tab() {
        detail(content(pantry = readyPantry(), selectedTab = PantryTab.HAVE))
        composeRule.onRoot().captureRoboImage(outputFile("ready_have_tab"))
    }

    @Test
    fun no_active_fridge() {
        detail(content(pantry = PantryState.NoActiveFridge))
        composeRule.onRoot().captureRoboImage(outputFile("no_active_fridge"))
    }

    @Test
    fun pantry_error() {
        detail(
            content(
                pantry = PantryState.Error(UiText.Dynamic("Không thể đối chiếu tủ lạnh.")),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("pantry_error"))
    }

    @Test
    fun pantry_loading() {
        detail(content(pantry = PantryState.Loading))
        composeRule.onRoot().captureRoboImage(outputFile("pantry_loading"))
    }

    @Test
    fun not_found() {
        detail(RecipeDetailUiState.NotFound)
        composeRule.onRoot().captureRoboImage(outputFile("not_found"))
    }

    @Test
    fun servings_scaled() {
        detail(content(pantry = readyPantry(), selectedTab = PantryTab.NEED, servings = 4))
        composeRule.onRoot().captureRoboImage(outputFile("servings_scaled"))
    }
}
