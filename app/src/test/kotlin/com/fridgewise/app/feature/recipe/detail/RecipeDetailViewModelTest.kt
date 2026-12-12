package com.fridgewise.app.feature.recipe.detail

import androidx.lifecycle.SavedStateHandle
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailabilityItem
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailError
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailException
import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import com.fridgewise.app.navigation.RecipeDetailDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repository: RecipeRepository,
        recipeId: String = "recipe-1",
    ) = RecipeDetailViewModel(
        savedStateHandle = SavedStateHandle(mapOf(RecipeDetailDestination.ARG_RECIPE_ID to recipeId)),
        repository = repository,
    )

    @Test
    fun `loads recipe details`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel(FakeDetailRecipeRepository())
            assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
            advanceUntilIdle()
            val content = viewModel.uiState.value as RecipeDetailUiState.Content
            assertEquals("recipe-1", content.recipe.id)
        }

    @Test
    fun `network failure moves to Error and retry reloads content`() =
        runTest(testDispatcher) {
            var shouldFail = true
            val repository =
                FakeDetailRecipeRepository(
                    onGetDetail = {
                        if (shouldFail) throw IOException("offline")
                        sampleRecipe()
                    },
                )

            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val error = viewModel.uiState.value as RecipeDetailUiState.Error
            assertEquals(UiText.Resource(R.string.recipe_detail_load_error), error.message)

            shouldFail = false
            viewModel.retry()
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeDetailUiState.Content
            assertEquals("recipe-1", content.recipe.id)
        }

    @Test
    fun `toggleIngredient and toggleStep toggle on and off`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel(FakeDetailRecipeRepository())
            advanceUntilIdle()

            viewModel.toggleIngredient("ing-1")
            viewModel.toggleStep(1)
            val checked = viewModel.uiState.value as RecipeDetailUiState.Content
            assertEquals(setOf("ing-1"), checked.checkedIngredientIds)
            assertEquals(setOf(1), checked.completedStepIndices)

            viewModel.toggleIngredient("ing-1")
            viewModel.toggleStep(1)
            val unchecked = viewModel.uiState.value as RecipeDetailUiState.Content
            assertTrue(unchecked.checkedIngredientIds.isEmpty())
            assertTrue(unchecked.completedStepIndices.isEmpty())
        }

    @Test
    fun `availability failure is non-fatal and retryPantry recovers to Ready`() =
        runTest(testDispatcher) {
            var shouldFail = true
            val repository =
                FakeDetailRecipeRepository(
                    onGetAvailability = { _, _ ->
                        if (shouldFail) throw RecipeDetailException(RecipeDetailError.Network)
                        matchedAvailability()
                    },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeDetailUiState.Content
            val pantryError = content.pantry as PantryState.Error
            assertEquals(UiText.Resource(R.string.recipe_pantry_error), pantryError.message)
            assertEquals("Gà nướng mật ong", content.recipe.name)

            shouldFail = false
            viewModel.retryPantry()
            advanceUntilIdle()

            val settled = viewModel.uiState.value as RecipeDetailUiState.Content
            val ready = settled.pantry as PantryState.Ready
            assertFalse(ready.isRefreshing)
            assertTrue(ready.itemsById.containsKey("ing-1"))
            assertEquals(2, repository.availabilityCalls.size)
        }

    @Test
    fun `unauthorized availability failure maps to access error message`() =
        runTest(testDispatcher) {
            val repository =
                FakeDetailRecipeRepository(
                    onGetAvailability = { _, _ ->
                        throw RecipeDetailException(RecipeDetailError.Unauthorized)
                    },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeDetailUiState.Content
            val pantryError = content.pantry as PantryState.Error
            assertEquals(UiText.Resource(R.string.recipe_search_access_error), pantryError.message)
        }

    @Test
    fun `no active fridge maps to NoActiveFridge pantry state`() =
        runTest(testDispatcher) {
            val repository =
                FakeDetailRecipeRepository(
                    onGetAvailability = { _, _ ->
                        RecipeAvailability.NoActiveFridge(
                            baseServings = 4,
                            servings = 4,
                            servingsScalable = true,
                        )
                    },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeDetailUiState.Content
            assertEquals(PantryState.NoActiveFridge, content.pantry)
            assertEquals(4, content.baseServings)
            assertEquals(4, content.servings)
        }

    @Test
    fun `detail not found moves to NotFound state`() =
        runTest(testDispatcher) {
            val repository =
                FakeDetailRecipeRepository(
                    onGetDetail = { throw RecipeDetailException(RecipeDetailError.NotFound) },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            assertEquals(RecipeDetailUiState.NotFound, viewModel.uiState.value)
        }

    @Test
    fun `unauthorized detail maps to access error state`() =
        runTest(testDispatcher) {
            val repository =
                FakeDetailRecipeRepository(
                    onGetDetail = { throw RecipeDetailException(RecipeDetailError.Unauthorized) },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val error = viewModel.uiState.value as RecipeDetailUiState.Error
            assertEquals(UiText.Resource(R.string.recipe_search_access_error), error.message)
        }

    @Test
    fun `detail network error maps to network error state`() =
        runTest(testDispatcher) {
            val repository =
                FakeDetailRecipeRepository(
                    onGetDetail = { throw RecipeDetailException(RecipeDetailError.Network) },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val error = viewModel.uiState.value as RecipeDetailUiState.Error
            assertEquals(UiText.Resource(R.string.recipe_search_network_error), error.message)
        }

    @Test
    fun `first onResume is ignored and later resumes silently refresh pantry`() =
        runTest(testDispatcher) {
            val repository = FakeDetailRecipeRepository()
            val viewModel = createViewModel(repository)
            advanceUntilIdle()
            assertEquals(1, repository.availabilityCalls.size)

            viewModel.onResume()
            advanceUntilIdle()
            assertEquals(1, repository.availabilityCalls.size)

            viewModel.onResume()
            advanceUntilIdle()

            assertEquals(2, repository.availabilityCalls.size)
            val ready = (viewModel.uiState.value as RecipeDetailUiState.Content).pantry as PantryState.Ready
            assertFalse(ready.isRefreshing)
        }

    @Test
    fun `selectTab persists across pantry refresh and ticks are preserved`() =
        runTest(testDispatcher) {
            val repository = FakeDetailRecipeRepository()
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            viewModel.toggleIngredient("ing-1")
            viewModel.toggleStep(0)
            viewModel.selectTab(PantryTab.HAVE)
            viewModel.onResume()
            viewModel.onResume()
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeDetailUiState.Content
            assertEquals(PantryTab.HAVE, content.selectedTab)
            assertEquals(setOf("ing-1"), content.checkedIngredientIds)
            assertEquals(setOf(0), content.completedStepIndices)
        }

    @Test
    fun `setServings debounces rapid changes into a single availability call`() =
        runTest(testDispatcher) {
            val repository = FakeDetailRecipeRepository()
            val viewModel = createViewModel(repository)
            advanceUntilIdle()
            assertEquals(1, repository.availabilityCalls.size)

            viewModel.setServings(6)
            assertEquals(6, (viewModel.uiState.value as RecipeDetailUiState.Content).servings)
            advanceTimeBy(100)
            viewModel.setServings(8)
            assertEquals(8, (viewModel.uiState.value as RecipeDetailUiState.Content).servings)
            advanceTimeBy(299)
            assertEquals(1, repository.availabilityCalls.size)
            advanceTimeBy(2)
            advanceUntilIdle()

            assertEquals(2, repository.availabilityCalls.size)
            assertEquals("recipe-1" to 8, repository.availabilityCalls.last())
        }

    @Test
    fun `setServings clamps to bounds and is a no-op when not scalable`() =
        runTest(testDispatcher) {
            val repository = FakeDetailRecipeRepository()
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            viewModel.setServings(0)
            assertEquals(1, (viewModel.uiState.value as RecipeDetailUiState.Content).servings)
            advanceUntilIdle()

            viewModel.setServings(99)
            assertEquals(20, (viewModel.uiState.value as RecipeDetailUiState.Content).servings)
            advanceUntilIdle()

            val notScalableRepository =
                FakeDetailRecipeRepository(
                    onGetDetail = { sampleRecipe().copy(servings = 0) },
                )
            val notScalable = createViewModel(notScalableRepository)
            advanceUntilIdle()

            val content = notScalable.uiState.value as RecipeDetailUiState.Content
            assertNull(content.baseServings)
            assertNull(content.servings)
            val availabilityCallsBefore = notScalableRepository.availabilityCalls.size
            notScalable.setServings(5)
            advanceUntilIdle()
            assertNull((notScalable.uiState.value as RecipeDetailUiState.Content).servings)
            assertEquals(availabilityCallsBefore, notScalableRepository.availabilityCalls.size)
        }

    @Test
    fun `setServings upper bound extends to baseServings above 20`() =
        runTest(testDispatcher) {
            val repository =
                FakeDetailRecipeRepository(
                    onGetDetail = { sampleRecipe().copy(servings = 24) },
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()
            assertEquals(24, (viewModel.uiState.value as RecipeDetailUiState.Content).baseServings)

            viewModel.setServings(25)
            assertEquals(24, (viewModel.uiState.value as RecipeDetailUiState.Content).servings)
            advanceUntilIdle()

            viewModel.setServings(23)
            assertEquals(23, (viewModel.uiState.value as RecipeDetailUiState.Content).servings)
            advanceUntilIdle()
            assertEquals("recipe-1" to 23, repository.availabilityCalls.last())
        }

    @Test
    fun `PantryBucketing sorts items into tabs and keeps sort order`() {
        val items =
            listOf(
                RecipeIngredientItem("a", "A", sortOrder = 1),
                RecipeIngredientItem("b", "B", sortOrder = 2),
                RecipeIngredientItem("c", "C", sortOrder = 3),
                RecipeIngredientItem("d", "D", sortOrder = 4),
            )
        val itemsById =
            mapOf(
                "a" to IngredientAvailabilityItem("a", "f1", IngredientAvailability.AVAILABLE),
                "b" to IngredientAvailabilityItem("b", "f2", IngredientAvailability.INSUFFICIENT),
                "c" to IngredientAvailabilityItem("c", "f3", IngredientAvailability.MISSING),
            )

        val (have, need) = PantryBucketing.split(items, itemsById)
        assertEquals(listOf("a", "d"), have.map { it.id })
        assertEquals(listOf("b", "c"), need.map { it.id })
        assertEquals(PantryTab.NEED, PantryBucketing.defaultTab(items, itemsById))
        assertEquals(PantryTab.HAVE, PantryBucketing.defaultTab(items.take(1), itemsById))
    }

    @Test
    fun `PantryBucketing progress counts only NEED ticks when ready and all when not`() {
        val items =
            listOf(
                RecipeIngredientItem("a", "A", sortOrder = 1),
                RecipeIngredientItem("b", "B", sortOrder = 2),
                RecipeIngredientItem("c", "C", sortOrder = 3),
            )
        val itemsById =
            mapOf(
                "a" to IngredientAvailabilityItem("a", "f1", IngredientAvailability.AVAILABLE),
                "b" to IngredientAvailabilityItem("b", "f2", IngredientAvailability.INSUFFICIENT),
                "c" to IngredientAvailabilityItem("c", "f3", IngredientAvailability.MISSING),
            )

        // Not-ready pantry: ticked / total across all rows.
        assertEquals(2 to 3, PantryBucketing.progress(items, null, setOf("a", "b")))

        // Ready: only NEED rows count; a ticked item that moved to HAVE is ignored.
        assertEquals(1 to 2, PantryBucketing.progress(items, itemsById, setOf("a", "b")))
        assertEquals(0 to 2, PantryBucketing.progress(items, itemsById, setOf("a")))
    }

    @Test
    fun `PantryBucketing headerCounter reports have count when ready and prepared when not`() {
        val items =
            listOf(
                RecipeIngredientItem("a", "A", sortOrder = 1),
                RecipeIngredientItem("b", "B", sortOrder = 2),
                RecipeIngredientItem("c", "C", sortOrder = 3),
            )
        val itemsById =
            mapOf(
                "a" to IngredientAvailabilityItem("a", "f1", IngredientAvailability.AVAILABLE),
                "b" to IngredientAvailabilityItem("b", "f2", IngredientAvailability.INSUFFICIENT),
                "c" to IngredientAvailabilityItem("c", "f3", IngredientAvailability.MISSING),
            )

        // Ready: header shows HAVE bucket / total regardless of ticks.
        assertEquals(
            PantryBucketing.HeaderCounter.HaveCount(1, 3),
            PantryBucketing.headerCounter(items, itemsById, setOf("a", "b")),
        )

        // Not ready: header shows ticked / total across all rows.
        assertEquals(
            PantryBucketing.HeaderCounter.Prepared(2, 3),
            PantryBucketing.headerCounter(items, null, setOf("a", "b")),
        )
    }

    private class FakeDetailRecipeRepository(
        private val onGetDetail: suspend (String) -> Recipe = { sampleRecipe() },
        private val onGetAvailability: suspend (String, Int?) -> RecipeAvailability =
            { _, _ -> matchedAvailability() },
    ) : RecipeRepository {
        var detailCalls = 0
        val availabilityCalls = mutableListOf<Pair<String, Int?>>()

        override suspend fun search(
            query: String,
            cookingMethod: String?,
            page: Int,
            limit: Int,
        ): RecipePage = RecipePage(emptyList(), page, limit, 0, 1)

        override suspend fun getRecipeDetail(recipeId: String): Recipe {
            detailCalls++
            return onGetDetail(recipeId)
        }

        override suspend fun getRecipeAvailability(
            recipeId: String,
            servings: Int?,
        ): RecipeAvailability {
            availabilityCalls += recipeId to servings
            return onGetAvailability(recipeId, servings)
        }
    }

    companion object {
        fun matchedAvailability(
            items: List<IngredientAvailabilityItem> =
                listOf(
                    IngredientAvailabilityItem(
                        recipeIngredientId = "ing-1",
                        ingredientId = "food-1",
                        availability = IngredientAvailability.AVAILABLE,
                    ),
                ),
        ) = RecipeAvailability.Matched(
            fridgeId = "fridge-1",
            evaluatedOn = "2026-12-05",
            baseServings = 4,
            servings = 4,
            servingsScalable = true,
            items = items,
        )

        private fun sampleRecipe() =
            Recipe(
                id = "recipe-1",
                name = "Gà nướng mật ong",
                category = "Thịt gà",
                cookingMethod = "Nướng",
                description = "Da giòn thơm lừng mật ong.",
                servings = 4,
                cookingTimeMinutes = 35,
                difficulty = "Dễ",
                videoUrl = "https://www.youtube.com/watch?v=abc",
                preparation = "Rửa sạch gà, để ráo.",
                instructions = listOf("Ướp gà 30 phút.", "Nướng ở 190 độ trong 25 phút."),
                servingText = "Dùng nóng kèm rau sống.",
                ingredientItems =
                    listOf(
                        RecipeIngredientItem(
                            id = "ing-1",
                            name = "Thịt gà",
                            quantityText = "500",
                            unitText = "g",
                            isEstimate = false,
                            sortOrder = 1,
                        ),
                    ),
            )
    }
}
