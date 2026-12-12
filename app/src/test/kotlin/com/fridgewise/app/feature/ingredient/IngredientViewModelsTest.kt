package com.fridgewise.app.feature.ingredient

import androidx.lifecycle.SavedStateHandle
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.inventory.domain.FoodError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IngredientViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val ingredient = CatalogIngredient("i1", "Đậu", "Rau củ", null, "g")

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun retryPreservesQueryAndShowsEmptyResults() =
        runTest(dispatcher) {
            val requests = mutableListOf<Pair<String, Int>>()
            val vm =
                vm { query, offset ->
                    requests += query to offset
                    if (requests.size == 1) throw FoodError.Network()
                    CatalogPage(emptyList(), false)
                }
            assertTrue(vm.results.value.loading)
            advanceUntilIdle()
            assertTrue(vm.results.value.error is FoodError.Network)
            vm.retry()
            advanceUntilIdle()
            assertEquals(listOf("đậu" to 0, "đậu" to 0), requests)
            assertEquals(CatalogListState<CatalogIngredient>(loading = false), vm.results.value)
        }

    @Test
    fun staleSearchIsCancelledAndPaginationRetryKeepsResults() =
        runTest(dispatcher) {
            var pageAttempts = 0
            val vm =
                vm { query, offset ->
                    if (query == "đậu") {
                        delay(2000)
                        error("Old request must be cancelled")
                    }
                    if (offset == 0) return@vm CatalogPage(listOf(ingredient), true)
                    if (++pageAttempts == 1) throw FoodError.Network()
                    CatalogPage(listOf(ingredient.copy(id = "i2")), false)
                }
            runCurrent()
            vm.search("đậu đen")
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(ingredient), vm.results.value.items)
            assertTrue(vm.results.value.error is FoodError.Network)
            vm.retry()
            advanceUntilIdle()
            assertEquals(
                listOf("i1", "i2"),
                vm.results.value.items
                    .map { it.id },
            )
        }

    @Test
    fun expiredSessionClearsResultsFromThePreviousPage() =
        runTest(dispatcher) {
            val vm =
                vm { _, offset ->
                    if (offset == 0) CatalogPage(listOf(ingredient), true) else throw FoodError.Unauthorized()
                }
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()
            assertTrue(
                vm.results.value.items
                    .isEmpty(),
            )
            assertTrue(vm.results.value.error is FoodError.Unauthorized)
        }

    @Test
    fun validatesQuantityAgainstDatabasePrecision() {
        assertEquals("2.25", catalogQuantity(" 2,2500 ")?.toPlainString())
        listOf("", "0", "-1", "0.00001", "12345678901", "1e3", "1,2.3").forEach { assertNull(catalogQuantity(it)) }
    }

    @Test
    fun addUsesSelectedIngredientAndRetriesTheSamePayloadWithTheSameKey() =
        runTest(dispatcher) {
            val attempts = mutableListOf<Pair<IngredientFoodDraft, String>>()
            val vm =
                addVm(FridgeRole.EDITOR) { draft, key ->
                    attempts += draft to key
                    if (attempts.size == 1) throw FoodError.Network()
                    "food-1"
                }
            advanceUntilIdle()
            vm.changeQuantity("0")
            vm.save()
            assertTrue(vm.state.value.saveError is FoodError.Validation)
            assertTrue(attempts.isEmpty())

            vm.changeQuantity("2,5")
            vm.selectUnit("kg")
            vm.save()
            vm.save()
            advanceUntilIdle()
            assertEquals(1, attempts.size)
            assertTrue(vm.state.value.saveError is FoodError.Network)
            vm.save()
            advanceUntilIdle()
            assertEquals(listOf(attempts.first(), attempts.first()), attempts)
            assertEquals(
                IngredientFoodDraft("fridge-1", "i1", "Đậu", "2.5".toBigDecimal(), "kg"),
                attempts.first().first,
            )
            assertTrue(vm.state.value.saved)
        }

    @Test
    fun viewerCannotSubmitToTheActiveFridge() =
        runTest(dispatcher) {
            val vm = addVm(FridgeRole.VIEWER) { _, _ -> error("Viewer must not call add_manual_food") }
            advanceUntilIdle()
            assertTrue(vm.state.value.error is FoodError.Forbidden)
            vm.save()
            advanceUntilIdle()
        }

    private fun addVm(
        role: FridgeRole,
        save: suspend (IngredientFoodDraft, String) -> String,
    ): IngredientDetailViewModel {
        val repository =
            object : IngredientRepository {
                override suspend fun search(
                    query: String,
                    offset: Int,
                ): CatalogPage<CatalogIngredient> = error("No search")

                override suspend fun getIngredient(id: String): IngredientSelection {
                    assertEquals(ingredient.id, id)
                    return IngredientSelection(ingredient, listOf("g", "kg"))
                }

                override suspend fun relatedRecipes(
                    id: String,
                    offset: Int,
                ): CatalogPage<RelatedRecipe> = error("No recipes")

                override suspend fun addFood(
                    draft: IngredientFoodDraft,
                    key: String,
                ) = save(draft, key)
            }
        return IngredientDetailViewModel(
            repository,
            LoadFridgeWorkspaceUseCase(ActiveFridgeRepository(role)),
            SavedStateHandle(mapOf("ingredientId" to ingredient.id, "action" to IngredientAction.ADD)),
        )
    }

    private fun vm(search: suspend (String, Int) -> CatalogPage<CatalogIngredient>): IngredientCatalogViewModel {
        val repository =
            object : IngredientRepository {
                override suspend fun search(
                    query: String,
                    offset: Int,
                ) = search(query, offset)

                override suspend fun getIngredient(id: String): IngredientSelection = error("Unexpected detail")

                override suspend fun relatedRecipes(
                    id: String,
                    offset: Int,
                ): CatalogPage<RelatedRecipe> = error("Unexpected recipes")

                override suspend fun addFood(
                    draft: IngredientFoodDraft,
                    key: String,
                ): String = error("Unexpected save")
            }
        return IngredientCatalogViewModel(repository, SavedStateHandle(mapOf("query" to "đậu")))
    }

    private class ActiveFridgeRepository(
        private val role: FridgeRole,
    ) : FridgeRepository {
        override suspend fun getFridges() = Result.success(listOf(Fridge("fridge-1", "Tủ thử nghiệm", role)))

        override suspend fun getActiveFridgeId() = Result.success("fridge-1")

        override suspend fun setActiveFridgeId(fridgeId: String?) = error("Unexpected settings write")

        override suspend fun createFridge(
            name: String,
            idempotencyKey: String,
        ) = error("Unexpected create")

        override suspend fun renameFridge(
            fridgeId: String,
            name: String,
        ) = error("Unexpected rename")

        override suspend fun joinFridgeByInviteCode(inviteCode: String) = error("Unexpected join")

        override suspend fun getInviteCode(fridgeId: String) = error("Unexpected invite")

        override suspend fun rotateInviteCode(
            fridgeId: String,
            ttlDays: Int,
        ) = error("Unexpected rotate")
    }
}
