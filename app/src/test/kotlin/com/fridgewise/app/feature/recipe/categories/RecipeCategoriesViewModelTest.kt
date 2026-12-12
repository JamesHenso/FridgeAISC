package com.fridgewise.app.feature.recipe.categories

import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipeCategoriesUseCase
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

/** VM1–VM5 in docs/contracts/F20_RECIPE_CATEGORIES.md §7.3. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeCategoriesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(repository: FakeRecipeCatalogRepository) =
        RecipeCategoriesViewModel(GetRecipeCategoriesUseCase(repository))

    @Test
    fun `VM1 loading then content`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeRecipeCatalogRepository())
            assertEquals(RecipeCategoriesUiState.Loading, vm.uiState.value)

            advanceUntilIdle()

            val content = vm.uiState.value as RecipeCategoriesUiState.Content
            assertEquals(3, content.categories.size)
        }

    @Test
    fun `VM2 empty catalog shows Empty`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeRecipeCatalogRepository(facets = { emptyList() }))
            advanceUntilIdle()
            assertEquals(RecipeCategoriesUiState.Empty, vm.uiState.value)
        }

    @Test
    fun `VM3 network error then retry succeeds`() =
        runTest(dispatcher) {
            var fail = true
            val repository =
                FakeRecipeCatalogRepository(facets = {
                    if (fail) throw RecipeCatalogException(RecipeCatalogError.Network) else FACETS
                })
            val vm = viewModel(repository)
            advanceUntilIdle()
            assertEquals(
                RecipeCategoriesUiState.Error(RecipeCategoriesViewModel.LOAD_FAILED),
                vm.uiState.value,
            )

            fail = false
            vm.retry()
            advanceUntilIdle()
            assertTrue(vm.uiState.value is RecipeCategoriesUiState.Content)
        }

    @Test
    fun `VM4 unauthorized asks to sign in again`() =
        runTest(dispatcher) {
            val vm =
                viewModel(
                    FakeRecipeCatalogRepository(
                        facets = { throw RecipeCatalogException(RecipeCatalogError.Unauthorized) },
                    ),
                )
            advanceUntilIdle()
            val error = vm.uiState.value as RecipeCategoriesUiState.Error
            assertTrue(error.requiresSignIn)
        }

    @Test
    fun `VM5 failed refresh keeps existing categories`() =
        runTest(dispatcher) {
            var fail = false
            val repository =
                FakeRecipeCatalogRepository(facets = {
                    if (fail) throw RecipeCatalogException(RecipeCatalogError.Network) else FACETS
                })
            val vm = viewModel(repository)
            advanceUntilIdle()

            fail = true
            vm.refresh()
            assertTrue((vm.uiState.value as RecipeCategoriesUiState.Content).isRefreshing)
            advanceUntilIdle()

            val content = vm.uiState.value as RecipeCategoriesUiState.Content
            assertEquals(3, content.categories.size)
            assertEquals(false, content.isRefreshing)
        }
}
