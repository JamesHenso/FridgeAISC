package com.fridgewise.app.feature.inventory

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.ingredient.CatalogIngredient
import com.fridgewise.app.feature.ingredient.CatalogPage
import com.fridgewise.app.feature.ingredient.IngredientRepository
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.inventory.domain.InventorySummary
import com.fridgewise.app.feature.inventory.domain.NoAccessibleFridgesException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `loads active fridge and filters by status without filtering foods by query`() =
        runTest(dispatcher) {
            val viewModel = InventoryViewModel(FakeInventoryRepository(dashboard()), FakeIngredientRepository())
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.selectFilter(InventoryFilter.USE_TODAY)
            viewModel.onQueryChange("rau")
            advanceTimeBy(InventoryViewModel.SEARCH_DEBOUNCE_MS)
            advanceUntilIdle()

            val content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals("Tủ bếp", content.dashboard.fridge.name)
            assertEquals(listOf("today"), content.filteredFoods.map { it.id })
        }

    @Test
    fun `shows empty state when user has no accessible fridge`() =
        runTest(dispatcher) {
            val viewModel =
                InventoryViewModel(
                    FakeInventoryRepository(failure = NoAccessibleFridgesException()),
                    FakeIngredientRepository(),
                )
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(InventoryUiState.EmptyNoFridges, viewModel.uiState.value)
        }

    @Test
    fun `keeps network error distinct from empty inventory`() =
        runTest(dispatcher) {
            val viewModel =
                InventoryViewModel(
                    FakeInventoryRepository(failure = IllegalStateException("Offline")),
                    FakeIngredientRepository(),
                )
            viewModel.refresh()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value is InventoryUiState.Error)
            assertEquals("Offline", (viewModel.uiState.value as InventoryUiState.Error).message)
        }

    @Test
    fun `active fridge fallback fails when saving the selected fridge fails`() =
        runTest(dispatcher) {
            val repository =
                object : FridgeRepository {
                    override suspend fun getFridges() = Result.success(listOf(Fridge("f1", "Tủ bếp", FridgeRole.OWNER)))

                    override suspend fun getActiveFridgeId() = Result.success(null)

                    override suspend fun setActiveFridgeId(fridgeId: String?) =
                        Result.failure<String?>(FridgeError.Network("Offline"))

                    override suspend fun createFridge(
                        name: String,
                        idempotencyKey: String,
                    ): Result<Fridge> = Result.failure(UnsupportedOperationException())

                    override suspend fun renameFridge(
                        fridgeId: String,
                        name: String,
                    ): Result<Fridge> = Result.failure(UnsupportedOperationException())

                    override suspend fun joinFridgeByInviteCode(inviteCode: String): Result<JoinFridgeResult> =
                        Result.failure(UnsupportedOperationException())

                    override suspend fun getInviteCode(fridgeId: String): Result<FridgeInviteCode> =
                        Result.failure(UnsupportedOperationException())

                    override suspend fun rotateInviteCode(
                        fridgeId: String,
                        ttlDays: Int,
                    ): Result<FridgeInviteCode> = Result.failure(UnsupportedOperationException())
                }

            assertTrue(LoadFridgeWorkspaceUseCase(repository)().isFailure)
        }

    @Test
    fun `latest refresh wins over stale success and failures after a fridge switch`() =
        runTest(dispatcher) {
            val newer = dashboard().let { it.copy(fridge = it.fridge.copy(id = "f2", name = "Tủ mới")) }
            val staleResults =
                listOf(
                    Result.success(dashboard()),
                    Result.failure(FridgeError.Forbidden("Revoked")),
                    Result.failure(NoAccessibleFridgesException()),
                )
            for (stale in staleResults) {
                val first = CompletableDeferred<Result<InventoryDashboard>>()
                val second = CompletableDeferred<Result<InventoryDashboard>>()
                val repository = QueuedInventoryRepository(listOf(first, second))
                val viewModel = InventoryViewModel(repository, FakeIngredientRepository())
                viewModel.refresh()
                runCurrent()
                viewModel.refresh()
                runCurrent()
                second.complete(Result.success(newer))
                runCurrent()
                first.complete(stale)
                advanceUntilIdle()
                val content = viewModel.uiState.value as InventoryUiState.Content
                assertEquals("f2", content.dashboard.fridge.id)
            }
        }

    @Test
    fun `access and authentication failures discard cached foods`() =
        runTest(dispatcher) {
            for (error in listOf(
                FridgeError.Forbidden("Revoked"),
                FridgeError.Unauthorized("Expired"),
                FridgeError.NotFound("Deleted"),
            )) {
                val initial = CompletableDeferred(Result.success(dashboard()))
                val failure = CompletableDeferred<Result<InventoryDashboard>>(Result.failure(error))
                val viewModel =
                    InventoryViewModel(
                        QueuedInventoryRepository(listOf(initial, failure)),
                        FakeIngredientRepository(),
                    )
                viewModel.refresh()
                advanceUntilIdle()
                viewModel.refresh()
                advanceUntilIdle()
                val state = viewModel.uiState.value as InventoryUiState.Error
                assertEquals(error is FridgeError.Unauthorized, state.requiresSignIn)
            }
        }

    @Test
    fun `filtering and searching preserve refresh progress and latest inputs on network failure`() =
        runTest(dispatcher) {
            val initial = CompletableDeferred(Result.success(dashboard()))
            val pending = CompletableDeferred<Result<InventoryDashboard>>()
            val viewModel =
                InventoryViewModel(
                    QueuedInventoryRepository(listOf(initial, pending)),
                    FakeIngredientRepository(),
                )
            viewModel.refresh()
            advanceUntilIdle()
            viewModel.refresh()
            runCurrent()
            viewModel.selectFilter(InventoryFilter.USE_TODAY)
            viewModel.onQueryChange("sua")
            advanceTimeBy(InventoryViewModel.SEARCH_DEBOUNCE_MS)
            runCurrent()
            assertTrue((viewModel.uiState.value as InventoryUiState.Content).isRefreshing)
            pending.complete(Result.failure(FridgeError.Network("Offline")))
            advanceUntilIdle()
            val content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals(InventoryFilter.USE_TODAY, content.filter)
            assertEquals("sua", content.query)
            assertEquals(listOf("today"), content.filteredFoods.map { it.id })
            assertEquals("Offline", content.errorMessage)
            assertEquals(false, content.isRefreshing)
            viewModel.selectFilter(InventoryFilter.EXPIRING_SOON)
            assertEquals("Offline", (viewModel.uiState.value as InventoryUiState.Content).errorMessage)
        }

    @Test
    fun `onQueryChange debounces and searches IngredientRepository without changing filteredFoods`() =
        runTest(dispatcher) {
            val tomato = CatalogIngredient("ing-1", "Cà chua", "Rau củ", null, "kg")
            val ingredientRepo =
                FakeIngredientRepository(
                    searchHandler = { query, offset ->
                        assertEquals("ca chua", query)
                        assertEquals(0, offset)
                        CatalogPage(listOf(tomato), hasMore = false)
                    },
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(dashboard()), ingredientRepo)
            viewModel.refresh()
            advanceUntilIdle()
            viewModel.selectFilter(InventoryFilter.USE_TODAY)

            viewModel.onQueryChange("ca chua")
            var content = viewModel.uiState.value as InventoryUiState.Content
            assertTrue(content.isSearchingIngredients)
            assertTrue(ingredientRepo.queries.isEmpty())
            assertEquals(listOf("today"), content.filteredFoods.map { it.id })

            advanceTimeBy(InventoryViewModel.SEARCH_DEBOUNCE_MS)
            advanceUntilIdle()

            content = viewModel.uiState.value as InventoryUiState.Content
            assertFalse(content.isSearchingIngredients)
            assertNull(content.ingredientSearchError)
            assertEquals(listOf(tomato), content.ingredientSearchResults)
            assertEquals(listOf("ca chua" to 0), ingredientRepo.queries)
            assertEquals(listOf("today"), content.filteredFoods.map { it.id })
        }

    @Test
    fun `clearing query cancels pending search and resets results and errors without network call`() =
        runTest(dispatcher) {
            val ingredientRepo =
                FakeIngredientRepository(
                    searchHandler = { _, _ -> throw FoodError.Network() },
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(dashboard()), ingredientRepo)
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.onQueryChange("thit")
            advanceTimeBy(InventoryViewModel.SEARCH_DEBOUNCE_MS)
            advanceUntilIdle()
            var content = viewModel.uiState.value as InventoryUiState.Content
            assertTrue(content.ingredientSearchError is FoodError.Network)

            viewModel.onQueryChange("ca")
            assertTrue((viewModel.uiState.value as InventoryUiState.Content).isSearchingIngredients)
            viewModel.onQueryChange("   ")
            advanceTimeBy(InventoryViewModel.SEARCH_DEBOUNCE_MS)
            advanceUntilIdle()

            content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals("   ", content.query)
            assertFalse(content.isSearchingIngredients)
            assertNull(content.ingredientSearchError)
            assertTrue(content.ingredientSearchResults.isEmpty())
            assertEquals(1, ingredientRepo.queries.size)
        }

    @Test
    fun `always exposes all 12 standard categories ordered by item count`() =
        runTest(dispatcher) {
            val today = LocalDate.parse("2026-11-28")
            val foods =
                listOf(
                    InventoryFood(
                        id = "v1",
                        fridgeId = "f1",
                        name = "Cải thìa",
                        rawName = null,
                        quantity = 1.0,
                        unit = "bó",
                        expiryDate = today.plusDays(5),
                        category = "Rau củ",
                        imageUrl = null,
                    ),
                    InventoryFood(
                        id = "v2",
                        fridgeId = "f1",
                        name = "Cà chua",
                        rawName = null,
                        quantity = 2.0,
                        unit = "quả",
                        expiryDate = today.plusDays(5),
                        category = "Rau củ",
                        imageUrl = "https://example.com/tomato.webp",
                    ),
                    InventoryFood(
                        id = "m1",
                        fridgeId = "f1",
                        name = "Ức gà",
                        rawName = null,
                        quantity = 0.5,
                        unit = "kg",
                        expiryDate = today.plusDays(5),
                        category = "Thịt, cá & trứng",
                        imageUrl = null,
                    ),
                )
            val customDashboard =
                InventoryDashboard(
                    fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                    summary = InventorySummary(3, 3, 0, 0, 0, today, 3),
                    foods = foods,
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(customDashboard), FakeIngredientRepository())
            viewModel.refresh()
            advanceUntilIdle()

            val content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals(12, content.categories.size)
            assertEquals(InventoryCategoryIcons.STANDARD_CATEGORIES.toSet(), content.categories.map { it.name }.toSet())
            assertEquals(listOf("Rau củ", "Thịt, cá & trứng"), content.categories.take(2).map { it.name })
            assertEquals(listOf(2, 1), content.categories.take(2).map { it.itemCount })
            assertTrue(content.categories.drop(2).all { it.itemCount == 0 })
            assertEquals(
                12,
                content.categories
                    .map { it.iconRes }
                    .distinct()
                    .size,
            )
        }

    @Test
    fun `always exposes all 12 standard categories even when fridge is empty`() =
        runTest(dispatcher) {
            val today = LocalDate.parse("2026-11-28")
            val emptyDashboard =
                InventoryDashboard(
                    fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                    summary = InventorySummary(0, 0, 0, 0, 0, today, 3),
                    foods = emptyList(),
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(emptyDashboard), FakeIngredientRepository())
            viewModel.refresh()
            advanceUntilIdle()

            val content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals(InventoryCategoryIcons.STANDARD_CATEGORIES, content.categories.map { it.name })
            assertTrue(content.categories.all { it.itemCount == 0 })
        }

    @Test
    fun `selectCategory filters foods and tapping again clears selection`() =
        runTest(dispatcher) {
            val today = LocalDate.parse("2026-11-28")
            val foods =
                listOf(
                    InventoryFood(
                        id = "f_veg",
                        fridgeId = "f1",
                        name = "Xà lách",
                        rawName = null,
                        quantity = 1.0,
                        unit = "bó",
                        expiryDate = today.plusDays(5),
                        category = "Rau củ",
                    ),
                    InventoryFood(
                        id = "f_dairy",
                        fridgeId = "f1",
                        name = "Sữa tươi",
                        rawName = null,
                        quantity = 2.0,
                        unit = "hộp",
                        expiryDate = today.plusDays(6),
                        category = "Sữa & chế phẩm",
                    ),
                )
            val customDashboard =
                InventoryDashboard(
                    fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                    summary = InventorySummary(2, 2, 0, 0, 0, today, 3),
                    foods = foods,
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(customDashboard), FakeIngredientRepository())
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.selectCategory("Sữa & chế phẩm")
            var content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals("Sữa & chế phẩm", content.selectedCategory)
            assertEquals(listOf("f_dairy"), content.filteredFoods.map { it.id })

            viewModel.selectCategory("Sữa & chế phẩm")
            content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals(null, content.selectedCategory)
            assertEquals(listOf("f_veg", "f_dairy"), content.filteredFoods.map { it.id })

            viewModel.selectCategory("Đồ uống")
            content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals("Đồ uống", content.selectedCategory)
            assertTrue(content.filteredFoods.isEmpty())
        }

    private class QueuedInventoryRepository(
        private val responses: List<CompletableDeferred<Result<InventoryDashboard>>>,
    ) : InventoryRepository {
        private var calls = 0

        override suspend fun loadDashboard(): InventoryDashboard {
            val response = responses[calls++]
            return withContext(NonCancellable) { response.await().getOrThrow() }
        }
    }

    private class FakeInventoryRepository(
        private val result: InventoryDashboard? = null,
        private val failure: Exception? = null,
    ) : InventoryRepository {
        override suspend fun loadDashboard(): InventoryDashboard {
            failure?.let { throw it }
            return requireNotNull(result)
        }
    }

    private class FakeIngredientRepository(
        private val searchHandler: suspend (String, Int) -> CatalogPage<CatalogIngredient> = { _, _ ->
            CatalogPage(emptyList(), hasMore = false)
        },
    ) : IngredientRepository {
        val queries = mutableListOf<Pair<String, Int>>()

        override suspend fun search(
            query: String,
            offset: Int,
        ): CatalogPage<CatalogIngredient> {
            queries += query to offset
            return searchHandler(query, offset)
        }
    }

    private fun dashboard(): InventoryDashboard {
        val today = LocalDate.parse("2026-11-28")
        val foods =
            listOf(
                InventoryFood("today", "f1", "Sữa", null, 1.0, "hộp", today),
                InventoryFood("soon", "f1", "Rau", null, 2.0, "bó", today.plusDays(2)),
            )
        return InventoryDashboard(
            Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
            InventorySummary(2, 0, 1, 1, 0, today, 3),
            foods,
        )
    }
}
