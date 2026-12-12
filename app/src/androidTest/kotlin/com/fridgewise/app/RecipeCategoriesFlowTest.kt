package com.fridgewise.app

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.feature.recipe.RecipeRoute
import com.fridgewise.app.feature.recipe.RecipeViewModel
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipeCategoriesUseCase
import com.fridgewise.app.feature.recipe.domain.usecase.SearchRecipesUseCase
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * FW-F20-C integration tests for the category filter users actually reach after the Auth/Recipes redesign (#32):
 * the category bar inside the Recipes tab. Real [RecipeRoute] + [RecipeViewModel] + use cases; only Supabase is
 * replaced by in-memory repositories. Case IDs refer to docs/contracts/F20_RECIPE_CATEGORIES.md §4.2.
 */
class RecipeCategoriesFlowTest {
    @get:Rule val composeRule = createComposeRule()

    private data class SearchCall(
        val method: String?,
        val category: String?,
    )

    private class FakeCatalog(
        var facets: () -> List<RecipeFacet> = { FACETS },
    ) : RecipeCatalogRepository {
        override suspend fun getCatalogFacets(): List<RecipeFacet> = facets()

        override suspend fun getRecipesByCategory(
            category: String,
            method: String?,
            offset: Long,
            limit: Int,
        ): RecipePage = error("Not used by the Recipes tab")
    }

    private class FakeRecipes : RecipeRepository {
        val calls = mutableListOf<SearchCall>()

        override suspend fun search(
            query: String,
            cookingMethod: String?,
            page: Int,
            limit: Int,
        ): RecipePage = search(query, cookingMethod, null, page, limit)

        override suspend fun search(
            query: String,
            cookingMethod: String?,
            category: String?,
            page: Int,
            limit: Int,
        ): RecipePage {
            calls += SearchCall(cookingMethod, category)
            val data =
                FACETS
                    .filter { category == null || it.category.trim() == category }
                    .filter { cookingMethod == null || it.method == cookingMethod }
                    .map { Recipe(id = it.name, name = it.name, cookingMethod = it.method) }
            return RecipePage(data = data, page = 1, limit = limit, total = data.size, totalPages = 1)
        }
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ): String = context.getString(id, *args)

    private fun launch(
        recipes: FakeRecipes,
        catalog: FakeCatalog = FakeCatalog(),
    ) {
        val viewModel = RecipeViewModel(SearchRecipesUseCase(recipes), GetRecipeCategoriesUseCase(catalog))
        composeRule.setContent {
            FridgeWiseTheme {
                RecipeRoute(sessionId = "test-session", isCategoriesVisible = true, viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
    }

    private fun pickMethod(method: String) {
        composeRule.onNodeWithTag("recipeMethodFilterBtn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recipeMethodSheetChip_$method").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun happyPath_selectCategory_thenCombineWithMethodFilter() {
        val recipes = FakeRecipes()
        launch(recipes)

        composeRule.onNodeWithText(text(R.string.recipe_count_all, FACETS.size)).assertIsDisplayed()
        composeRule.onNodeWithTag("recipeCategory_Thịt gà").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.recipe_count_category, 3, "Thịt gà")).assertIsDisplayed()
        assertEquals(SearchCall(null, "Thịt gà"), recipes.calls.last())

        pickMethod("Chiên")

        composeRule.onNodeWithText(text(R.string.recipe_count_category, 1, "Thịt gà")).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.recipe_active_method_chip, "Chiên")).assertIsDisplayed()
        composeRule.onNodeWithText("Gà chiên nước mắm").assertIsDisplayed()
        assertEquals(SearchCall("Chiên", "Thịt gà"), recipes.calls.last())
    }

    @Test
    fun edge_e6_e7_categoryWithSlashAndPaddedValue_reachesRepositoryTrimmed() {
        val recipes = FakeRecipes()
        launch(recipes)

        // Facets contain both "Mực/Bạch tuộc" and " Mực/Bạch tuộc ": the bar shows one chip with both recipes.
        composeRule.onNodeWithTag("recipeCategory_Mực/Bạch tuộc").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.recipe_count_category, 2, "Mực/Bạch tuộc")).assertIsDisplayed()
        assertEquals("Mực/Bạch tuộc", recipes.calls.last().category)
    }

    @Test
    fun edge_e8_methodWithNoRecipesInCategory_showsEmptyAndClearFiltersRestoresAll() {
        val recipes = FakeRecipes()
        launch(recipes)

        composeRule.onNodeWithTag("recipeCategory_Thịt gà").performClick()
        composeRule.waitForIdle()
        pickMethod("Quay/Rôti")

        composeRule.onNodeWithText(text(R.string.recipe_count_category, 0, "Thịt gà")).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.recipe_empty)).assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.recipe_clear_filters)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.recipe_count_all, FACETS.size)).assertIsDisplayed()
        assertEquals(SearchCall(null, null), recipes.calls.last())
    }

    @Test
    fun negative_e2_categoryFacetsFail_barFallsBackToAllAndRecipesStillLoad() {
        val recipes = FakeRecipes()
        launch(recipes, FakeCatalog(facets = { throw RecipeCatalogException(RecipeCatalogError.Network) }))

        composeRule.onNodeWithTag("recipeCategory_all").assertIsDisplayed()
        composeRule.onNodeWithTag("recipeCategory_Thịt gà").assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.recipe_count_all, FACETS.size)).assertIsDisplayed()
        composeRule.onNodeWithText("Gà chiên nước mắm").assertIsDisplayed()
        assertEquals(SearchCall(null, null), recipes.calls.last())
    }

    @Test
    fun edge_selectAll_afterCategory_resetsCategoryButKeepsMethod() {
        val recipes = FakeRecipes()
        launch(recipes)

        composeRule.onNodeWithTag("recipeCategory_Thịt gà").performClick()
        composeRule.waitForIdle()
        pickMethod("Nướng")
        composeRule.onNodeWithTag("recipeCategory_all").performClick()
        composeRule.waitForIdle()

        // "Nướng" exists in both Thịt gà and Mực/Bạch tuộc.
        composeRule.onNodeWithText(text(R.string.recipe_count_all, 2)).assertIsDisplayed()
        assertEquals(SearchCall("Nướng", null), recipes.calls.last())
    }

    private companion object {
        val FACETS =
            listOf(
                RecipeFacet("Gà chiên nước mắm", "Thịt gà", "Chiên", null),
                RecipeFacet("Cánh gà nướng", "Thịt gà", "Nướng", null),
                RecipeFacet("Gà xào sả ớt", "Thịt gà", "Món xào", null),
                RecipeFacet("Mực hấp gừng", "Mực/Bạch tuộc", "Hấp/Tiềm", null),
                RecipeFacet("Bạch tuộc nướng", " Mực/Bạch tuộc ", "Nướng", null),
                RecipeFacet("Canh chua cá lóc", "Cá", "Canh/Súp", null),
            )
    }
}
