package com.fridgewise.app.feature.recipe.categories

import androidx.lifecycle.SavedStateHandle
import com.fridgewise.app.feature.recipe.domain.model.MethodCount
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipesByCategoryUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** L1–L7 in docs/contracts/F20_RECIPE_CATEGORIES.md §7.4. */
@OptIn(ExperimentalCoroutinesApi::class)
class CategoryRecipesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val methods = listOf(MethodCount("Chiên", 10), MethodCount("Nướng", 6))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(repository: FakeRecipeCatalogRepository) =
        CategoryRecipesViewModel(
            SavedStateHandle(
                mapOf(
                    CategoryRecipesDestination.ARG_CATEGORY to "Thịt gà",
                    CategoryRecipesDestination.ARG_METHOD_COUNTS to CategoryRecipesDestination.encodeMethods(methods),
                ),
            ),
            GetRecipesByCategoryUseCase(repository),
        )

    @Test
    fun `L1 first page of the category`() =
        runTest(dispatcher) {
            val repository = FakeRecipeCatalogRepository()
            val vm = viewModel(repository)
            advanceUntilIdle()

            assertEquals(PageCall("Thịt gà", null, 0, 20), repository.pageCalls.single())
            val state = vm.uiState.value
            assertEquals(methods, state.methods)
            assertEquals(20, state.recipes.size)
            assertEquals(26, state.total)
            assertEquals(ListStatus.Idle, state.status)
        }

    @Test
    fun `L2 load more appends and stops at total`() =
        runTest(dispatcher) {
            val repository =
                FakeRecipeCatalogRepository(pages = { call ->
                    val size = if (call.offset == 0L) 20 else 6
                    FakeRecipeCatalogRepository.page(recipes(size, call.offset.toInt()), total = 26, call)
                })
            val vm = viewModel(repository)
            advanceUntilIdle()

            vm.loadMore()
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()

            assertEquals(listOf(0L, 20L), repository.pageCalls.map { it.offset })
            assertEquals(26, vm.uiState.value.recipes.size)
        }

    @Test
    fun `L3 and L4 chips filter and reset`() =
        runTest(dispatcher) {
            val repository = FakeRecipeCatalogRepository()
            val vm = viewModel(repository)
            advanceUntilIdle()

            vm.onMethodSelected("Chiên")
            advanceUntilIdle()
            vm.onMethodSelected(null)
            advanceUntilIdle()

            assertEquals(listOf(null, "Chiên", null), repository.pageCalls.map { it.method })
            assertTrue(repository.pageCalls.all { it.offset == 0L })
        }

    @Test
    fun `L5 load more failure keeps list and retries`() =
        runTest(dispatcher) {
            var failMore = true
            val repository =
                FakeRecipeCatalogRepository(pages = { call ->
                    if (call.offset > 0 && failMore) throw RecipeCatalogException(RecipeCatalogError.Network)
                    FakeRecipeCatalogRepository.page(
                        recipes(
                            if (call.offset ==
                                0L
                            ) {
                                20
                            } else {
                                6
                            },
                            call.offset.toInt(),
                        ),
                        26,
                        call,
                    )
                })
            val vm = viewModel(repository)
            advanceUntilIdle()

            vm.loadMore()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.status is ListStatus.LoadMoreError)
            assertEquals(20, vm.uiState.value.recipes.size)

            failMore = false
            vm.retryLoadMore()
            advanceUntilIdle()
            assertEquals(26, vm.uiState.value.recipes.size)
            assertEquals(20L, repository.pageCalls.last().offset)
        }

    @Test
    fun `L6 only the latest chip result is shown`() =
        runTest(dispatcher) {
            val repository =
                FakeRecipeCatalogRepository(pages = { call ->
                    val label = call.method ?: "all"
                    FakeRecipeCatalogRepository.page(
                        listOf(recipes(1).first().copy(id = label, name = label)),
                        total = 1,
                        call,
                    )
                })
            val vm = viewModel(repository)
            advanceUntilIdle()

            repository.gates["Chiên"] = CompletableDeferred()
            vm.onMethodSelected("Chiên")
            vm.onMethodSelected("Nướng")
            advanceUntilIdle()
            repository.gates.getValue("Chiên").complete(Unit)
            advanceUntilIdle()

            assertEquals("Nướng", vm.uiState.value.selectedMethod)
            assertEquals(
                listOf("Nướng"),
                vm.uiState.value.recipes
                    .map { it.id },
            )
        }

    @Test
    fun `L7 empty filter result then clear filter`() =
        runTest(dispatcher) {
            val repository =
                FakeRecipeCatalogRepository(pages = { call ->
                    if (call.method == "Nướng") {
                        FakeRecipeCatalogRepository.page(emptyList(), 0, call)
                    } else {
                        FakeRecipeCatalogRepository.page(recipes(5), 5, call)
                    }
                })
            val vm = viewModel(repository)
            advanceUntilIdle()

            vm.onMethodSelected("Nướng")
            advanceUntilIdle()
            assertEquals(ListStatus.Empty, vm.uiState.value.status)

            vm.clearFilter()
            advanceUntilIdle()
            assertEquals(null, vm.uiState.value.selectedMethod)
            assertEquals(5, vm.uiState.value.recipes.size)
        }

    @Test
    fun `unauthorized first page asks to sign in again`() =
        runTest(dispatcher) {
            val vm =
                viewModel(
                    FakeRecipeCatalogRepository(
                        pages = { throw RecipeCatalogException(RecipeCatalogError.Unauthorized) },
                    ),
                )
            advanceUntilIdle()
            assertTrue((vm.uiState.value.status as ListStatus.Error).requiresSignIn)
        }
}
