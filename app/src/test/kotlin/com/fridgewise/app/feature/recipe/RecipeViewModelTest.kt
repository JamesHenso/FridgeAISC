package com.fridgewise.app.feature.recipe

import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipeCategoriesUseCase
import com.fridgewise.app.feature.recipe.domain.usecase.SearchRecipesUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `network error on first page can be retried without resuming old pagination`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository()
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()
            repository.nextError = RecipeCatalogException(RecipeCatalogError.Network, IOException("offline"))

            viewModel.onQueryChange("ca")
            advanceUntilIdle()
            assertEquals(
                RecipeUiState.Error(UiText.Resource(R.string.recipe_search_network_error)),
                viewModel.uiState.value,
            )
            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(1, 1), repository.calls.map { it.page })

            viewModel.retry()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value is RecipeUiState.Content)
            assertEquals(listOf(1, 1, 1), repository.calls.map { it.page })
            assertEquals("ca", repository.calls.last().query)
        }

    @Test
    fun `successful search with no rows reports empty for that query`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository(pageOne = emptyList())
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            viewModel.onQueryChange("zzz")
            advanceUntilIdle()

            assertEquals(RecipeUiState.Empty("zzz"), viewModel.uiState.value)
            assertEquals(0, viewModel.totalCount.value)
        }

    @Test
    fun `query changes are debounced`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository()
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()
            repository.calls.clear()

            viewModel.onQueryChange("gà")
            advanceTimeBy(399)
            assertTrue(repository.calls.isEmpty())
            advanceTimeBy(1)
            advanceUntilIdle()

            assertEquals(1, repository.calls.size)
            assertEquals("gà", repository.calls.single().query)
        }

    @Test
    fun `method change resets to first page and keeps query`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository()
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()
            repository.calls.clear()

            viewModel.onQueryChange("canh")
            advanceUntilIdle()
            repository.calls.clear()
            viewModel.onMethodSelected("Canh/Súp")
            advanceUntilIdle()

            assertEquals("canh", repository.calls.single().query)
            assertEquals("Canh/Súp", repository.calls.single().method)
            assertEquals(1, repository.calls.single().page)
        }

    @Test
    fun `load more appends unique recipes and stops after last page`() =
        runTest(testDispatcher) {
            val repository =
                FakeRecipeRepository(
                    pageOne =
                        listOf(
                            Recipe(id = "1", name = "Một"),
                            Recipe(id = "2", name = "Hai"),
                        ),
                    pageTwo =
                        listOf(
                            Recipe(id = "2", name = "Hai trùng"),
                            Recipe(id = "3", name = "Ba"),
                        ),
                )
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()

            viewModel.loadMore()
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeUiState.Content
            assertEquals(listOf("1", "2", "3"), content.recipes.map { it.id })
            assertEquals(false, content.hasMore)
        }

    @Test
    fun `pagination error retries the failed page`() =
        runTest(testDispatcher) {
            val repository =
                FakeRecipeRepository(
                    failPageTwoOnce = true,
                    pageOne = listOf(Recipe(id = "1", name = "Một")),
                    pageTwo = listOf(Recipe(id = "2", name = "Hai")),
                )
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()

            viewModel.loadMore()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value is RecipeUiState.PaginationError)

            viewModel.retryLoadMore()
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeUiState.Content
            assertEquals(listOf("1", "2"), content.recipes.map { it.id })
            assertEquals(listOf(1, 2, 2), repository.calls.map { it.page })
        }

    @Test
    fun `latest request ignores stale result`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository(delayedQuery = "cũ")
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()

            viewModel.onQueryChange("cũ")
            advanceTimeBy(400)
            viewModel.onQueryChange("mới")
            advanceTimeBy(400)
            advanceUntilIdle()

            val content = viewModel.uiState.value
            assertTrue(content is RecipeUiState.Empty || content is RecipeUiState.Content)
            assertEquals("mới", repository.calls.last().query)
        }

    @Test
    fun `submit search skips debounce and avoids duplicate request`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository()
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()
            repository.calls.clear()

            viewModel.onQueryChange("cá")
            viewModel.submitSearch()
            advanceUntilIdle()

            assertEquals(1, repository.calls.size)
            assertEquals("cá", repository.calls.single().query)
        }

    @Test
    fun `filter change cancels in flight pagination`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository(delayPageTwo = true)
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()

            viewModel.loadMore()
            advanceTimeBy(1)
            viewModel.onMethodSelected("Kho")
            advanceUntilIdle()

            val content = viewModel.uiState.value as RecipeUiState.Content
            assertEquals(listOf("1"), content.recipes.map { it.id })
            assertEquals("Kho", repository.calls.last().method)
            assertEquals(1, repository.calls.last().page)
        }

    @Test
    fun `logout and login clear previous recipe session`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository()
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            viewModel.onSessionChanged("session-1")
            advanceUntilIdle()

            viewModel.onQueryChange("cá kho")
            advanceUntilIdle()
            viewModel.onMethodSelected("Kho")
            advanceUntilIdle()

            viewModel.onSessionEnded("session-1")
            assertEquals(RecipeUiState.Initial, viewModel.uiState.value)
            assertEquals("", viewModel.query.value)
            assertEquals(RecipeCookingMethods.ALL, viewModel.selectedMethod.value)

            viewModel.onSessionChanged("session-2")
            advanceUntilIdle()

            assertEquals("", repository.calls.last().query)
            assertEquals(null, repository.calls.last().method)
            assertEquals(1, repository.calls.last().page)
        }

    @Test
    fun `loads dynamic categories and updates totalCount on category and method selection`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository(totalCount = 26)
            val catalogRepository =
                FakeCatalogRepository(
                    listOf(
                        RecipeFacet("Gà nướng", "Thịt gà", "Nướng", null),
                        RecipeFacet("Gà kho", "Thịt gà", "Kho", null),
                        RecipeFacet("Cá kho", "Cá", "Kho", null),
                    ),
                )
            val viewModel =
                RecipeViewModel(
                    SearchRecipesUseCase(repository),
                    GetRecipeCategoriesUseCase(catalogRepository),
                )
            advanceUntilIdle()

            assertEquals(listOf("Thịt gà", "Cá"), viewModel.categories.value.map { it.name })
            assertEquals(26, viewModel.totalCount.value)
            assertEquals(null, viewModel.selectedCategory.value)

            repository.calls.clear()
            viewModel.onCategorySelected("Thịt gà")
            advanceUntilIdle()

            assertEquals("Thịt gà", viewModel.selectedCategory.value)
            assertEquals("Thịt gà", repository.calls.single().category)
            assertEquals(1, repository.calls.single().page)

            viewModel.clearFilters()
            advanceUntilIdle()

            assertEquals(null, viewModel.selectedCategory.value)
            assertEquals(RecipeCookingMethods.ALL, viewModel.selectedMethod.value)
            assertEquals("", viewModel.query.value)
        }

    @Test
    fun `category fetch failure does not block recipe search`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository(totalCount = 12)
            val catalogRepository = FakeCatalogRepository(shouldFail = true)
            val viewModel =
                RecipeViewModel(
                    SearchRecipesUseCase(repository),
                    GetRecipeCategoriesUseCase(catalogRepository),
                )
            advanceUntilIdle()

            assertTrue(viewModel.categories.value.isEmpty())
            assertTrue(viewModel.uiState.value is RecipeUiState.Content)
            assertEquals(12, viewModel.totalCount.value)
        }

    @Test
    fun `initial onSessionChanged after cold start load does not trigger duplicate search`() =
        runTest(testDispatcher) {
            val repository = FakeRecipeRepository(totalCount = 10)
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()
            assertEquals(1, repository.calls.size)

            viewModel.onSessionChanged("session-1")
            advanceUntilIdle()

            assertEquals(1, repository.calls.size)
        }

    @Test
    fun unauthorizedSearchAndPaginationRequireSignIn() =
        runTest {
            val repository = FakeRecipeRepository()
            val viewModel = RecipeViewModel(SearchRecipesUseCase(repository))
            advanceUntilIdle()

            val accessError =
                RecipeUiState.Error(
                    message = UiText.Resource(R.string.recipe_search_access_error),
                    requiresSignIn = true,
                )
            repository.nextError = RecipeCatalogException(RecipeCatalogError.Unauthorized)
            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(2, repository.calls.last().page)
            assertEquals(accessError, viewModel.uiState.value)
            assertEquals(0, viewModel.totalCount.value)

            repository.nextError = RecipeCatalogException(RecipeCatalogError.Unauthorized)
            viewModel.submitSearch()
            advanceUntilIdle()
            assertEquals(1, repository.calls.last().page)
            assertEquals(accessError, viewModel.uiState.value)
        }

    private class FakeCatalogRepository(
        private val facets: List<RecipeFacet> = emptyList(),
        private val shouldFail: Boolean = false,
    ) : RecipeCatalogRepository {
        override suspend fun getCatalogFacets(): List<RecipeFacet> {
            if (shouldFail) throw IllegalStateException("Network error")
            return facets
        }

        override suspend fun getRecipesByCategory(
            category: String,
            method: String?,
            offset: Long,
            limit: Int,
        ): RecipePage = RecipePage(emptyList(), 1, limit, 0, 1)
    }

    private class FakeRecipeRepository(
        private val pageOne: List<Recipe> =
            listOf(Recipe(id = "1", name = "Gà")),
        private val pageTwo: List<Recipe> =
            listOf(Recipe(id = "2", name = "Canh")),
        private val failPageTwoOnce: Boolean = false,
        private val delayedQuery: String? = null,
        private val delayPageTwo: Boolean = false,
        private val totalCount: Int? = null,
    ) : RecipeRepository {
        val calls = mutableListOf<Call>()
        var nextError: Exception? = null
        private var failedOnce = false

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
            calls += Call(query, cookingMethod, category, page)
            nextError?.let {
                nextError = null
                throw it
            }
            if (query == delayedQuery) delay(100)
            if (page == 2 && delayPageTwo) delay(100)
            if (page == 2 && failPageTwoOnce && !failedOnce) {
                failedOnce = true
                throw IllegalStateException("Test pagination failure")
            }
            val data = if (page == 1) pageOne else pageTwo
            val totalPages = if (data.isEmpty()) 1 else 2
            return RecipePage(data, page, limit, totalCount ?: (data.size + pageOne.size), totalPages)
        }
    }

    private data class Call(
        val query: String,
        val method: String?,
        val category: String?,
        val page: Int,
    )
}
