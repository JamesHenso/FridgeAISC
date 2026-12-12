package com.fridgewise.app.feature.inventory

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.inventory.domain.InventorySummary
import com.fridgewise.app.feature.inventory.domain.ManualFood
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `loads active fridge and filters accent insensitive query and category`() =
        runTest(dispatcher) {
            val viewModel = InventoryViewModel(FakeInventoryRepository(dashboard()))
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.selectFilter(InventoryFilter.USE_TODAY)
            viewModel.onQueryChange("sua")
            advanceTimeBy(InventoryViewModel.SEARCH_DEBOUNCE_MS)
            advanceUntilIdle()

            val content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals("Tủ bếp", content.dashboard.fridge.name)
            assertEquals(listOf("today"), content.filteredFoods.map { it.id })
        }

    @Test
    fun `shows empty state when user has no accessible fridge`() =
        runTest(dispatcher) {
            val viewModel = InventoryViewModel(FakeInventoryRepository(failure = NoAccessibleFridgesException()))
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(InventoryUiState.EmptyNoFridges, viewModel.uiState.value)
        }

    @Test
    fun `keeps network error distinct from empty inventory`() =
        runTest(dispatcher) {
            val viewModel = InventoryViewModel(FakeInventoryRepository(failure = IllegalStateException("Offline")))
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
                val viewModel = InventoryViewModel(repository)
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
                val viewModel = InventoryViewModel(QueuedInventoryRepository(listOf(initial, failure)))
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
            val viewModel = InventoryViewModel(QueuedInventoryRepository(listOf(initial, pending)))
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
    fun `manual intake sends normalized values once and reuses the key on retry`() =
        runTest(dispatcher) {
            val repository = FakeInventoryRepository(dashboard())
            repository.writeFailure = FridgeError.Network("Offline")
            val viewModel = InventoryViewModel(repository)
            viewModel.refresh()
            advanceUntilIdle()
            viewModel.openManualFood()
            viewModel.saveManualFood()
            assertTrue(requireNotNull(viewModel.manualFood.value).showErrors)
            assertTrue(repository.writes.isEmpty())

            viewModel.updateManualFood(ManualFoodField.NAME, " Táo ")
            viewModel.updateManualFood(ManualFoodField.QUANTITY, "1,25")
            viewModel.updateManualFood(ManualFoodField.UNIT, " KG ")
            viewModel.updateManualFood(ManualFoodField.EXPIRY_DATE, "31/02/2028")
            viewModel.updateManualFood(ManualFoodField.PRICE, "25.000 đ")
            viewModel.saveManualFood()
            assertTrue(repository.writes.isEmpty())

            viewModel.updateManualFood(ManualFoodField.EXPIRY_DATE, "29/02/2028")
            viewModel.saveManualFood()
            viewModel.saveManualFood()
            assertTrue(requireNotNull(viewModel.manualFood.value).isSaving)
            advanceUntilIdle()
            val first = repository.writes.single()
            assertEquals("f1", first.first)
            assertEquals(ManualFood("Táo", BigDecimal("1.25"), "kg", LocalDate.of(2028, 2, 29), 25_000), first.second)
            assertEquals("Offline", viewModel.manualFood.value?.saveError)

            repository.writeFailure = null
            viewModel.updateManualFood(ManualFoodField.PRICE, "25000")
            viewModel.saveManualFood()
            advanceUntilIdle()
            assertEquals(listOf(first, first), repository.writes)
            assertEquals(null, viewModel.manualFood.value)
            assertEquals(2, repository.loads)
        }

    @Test
    fun `viewer cannot open manual intake`() =
        runTest(dispatcher) {
            val readOnly = dashboard().let { it.copy(fridge = it.fridge.copy(role = FridgeRole.VIEWER)) }
            val repository = FakeInventoryRepository(readOnly)
            val viewModel = InventoryViewModel(repository)
            viewModel.refresh()
            advanceUntilIdle()
            viewModel.openManualFood()
            assertEquals(null, viewModel.manualFood.value)
            assertTrue(repository.writes.isEmpty())
        }

    @Test
    fun `derives non empty categories with representative food prioritizing image url`() =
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
                        category = "Rau & quả dùng nấu ăn",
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
                        category = "Rau & quả dùng nấu ăn",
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
                        category = "Thịt gia cầm",
                        imageUrl = null,
                    ),
                )
            val customDashboard =
                InventoryDashboard(
                    fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                    summary = InventorySummary(3, 3, 0, 0, 0, today, 3),
                    foods = foods,
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(customDashboard))
            viewModel.refresh()
            advanceUntilIdle()

            val content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals(listOf("Rau & quả dùng nấu ăn", "Thịt gia cầm"), content.categories.map { it.name })
            assertEquals(listOf(2, 1), content.categories.map { it.itemCount })
            assertEquals("v2", content.categories[0].representativeFood.id)
            assertEquals("m1", content.categories[1].representativeFood.id)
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
                        category = "Rau & quả dùng nấu ăn",
                    ),
                    InventoryFood(
                        id = "f_dairy",
                        fridgeId = "f1",
                        name = "Sữa tươi",
                        rawName = null,
                        quantity = 2.0,
                        unit = "hộp",
                        expiryDate = today.plusDays(6),
                        category = "Sữa & phô mai",
                    ),
                )
            val customDashboard =
                InventoryDashboard(
                    fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                    summary = InventorySummary(2, 2, 0, 0, 0, today, 3),
                    foods = foods,
                )
            val viewModel = InventoryViewModel(FakeInventoryRepository(customDashboard))
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.selectCategory("Sữa & phô mai")
            var content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals("Sữa & phô mai", content.selectedCategory)
            assertEquals(listOf("f_dairy"), content.filteredFoods.map { it.id })

            viewModel.selectCategory("Sữa & phô mai")
            content = viewModel.uiState.value as InventoryUiState.Content
            assertEquals(null, content.selectedCategory)
            assertEquals(listOf("f_veg", "f_dairy"), content.filteredFoods.map { it.id })
        }

    private class QueuedInventoryRepository(
        private val responses: List<CompletableDeferred<Result<InventoryDashboard>>>,
    ) : InventoryRepository {
        private var calls = 0

        override suspend fun loadDashboard(): InventoryDashboard {
            val response = responses[calls++]
            return withContext(NonCancellable) { response.await().getOrThrow() }
        }

        override suspend fun addManualFood(
            fridgeId: String,
            food: ManualFood,
            idempotencyKey: String,
        ): Unit = error("Unexpected write")
    }

    private class FakeInventoryRepository(
        private val result: InventoryDashboard? = null,
        private val failure: Exception? = null,
    ) : InventoryRepository {
        var loads = 0
        var writeFailure: FridgeError? = null
        val writes = mutableListOf<Triple<String, ManualFood, String>>()

        override suspend fun loadDashboard(): InventoryDashboard {
            loads++
            failure?.let { throw it }
            return requireNotNull(result)
        }

        override suspend fun addManualFood(
            fridgeId: String,
            food: ManualFood,
            idempotencyKey: String,
        ) {
            writes += Triple(fridgeId, food, idempotencyKey)
            writeFailure?.let { throw it }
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
