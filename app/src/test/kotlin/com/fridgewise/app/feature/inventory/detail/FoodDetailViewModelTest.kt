package com.fridgewise.app.feature.inventory.detail

import androidx.lifecycle.SavedStateHandle
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.CalculateExpiryStatusUseCase
import com.fridgewise.app.feature.inventory.domain.ChangeFoodStockUseCase
import com.fridgewise.app.feature.inventory.domain.DiscardReason
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.GetFoodCategoriesUseCase
import com.fridgewise.app.feature.inventory.domain.GetFoodDetailUseCase
import com.fridgewise.app.feature.inventory.domain.StockChange
import com.fridgewise.app.feature.inventory.domain.UpdateFoodDetailsUseCase
import com.fridgewise.app.navigation.FoodDetailDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** Contract §7.4. */
@OptIn(ExperimentalCoroutinesApi::class)
class FoodDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(repository: FakeFoodRepository) =
        FoodDetailViewModel(
            SavedStateHandle(mapOf(FoodDetailDestination.ARG_FOOD_ID to repository.detail.food.id)),
            GetFoodDetailUseCase(repository),
            GetFoodCategoriesUseCase(repository),
            UpdateFoodDetailsUseCase(repository),
            ChangeFoodStockUseCase(repository),
            CalculateExpiryStatusUseCase(),
        )

    private val FoodDetailViewModel.content get() = uiState.value as FoodDetailUiState.Content

    @Test
    fun `editor on an active lot can edit`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository())
            advanceUntilIdle()
            assertTrue(vm.content.canEdit)
            assertNull(vm.content.readOnlyReason)
            assertEquals(3, vm.content.events.size)
        }

    @Test
    fun `viewer is read only (E1)`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository(FoodFixtures.detail(role = FridgeRole.VIEWER)))
            advanceUntilIdle()
            assertFalse(vm.content.canEdit)
            assertEquals(ReadOnlyReason.VIEWER, vm.content.readOnlyReason)
            vm.openSheet(FoodSheet.STOCK)
            assertNull(vm.content.activeSheet)
        }

    @Test
    fun `discarded lot is read only (E2)`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository(FoodFixtures.detail(food = FoodFixtures.milkDiscarded)))
            advanceUntilIdle()
            assertFalse(vm.content.canEdit)
            assertEquals(ReadOnlyReason.DISCARDED, vm.content.readOnlyReason)
        }

    @Test
    fun `network failure keeps the key and retry re-sends the same key (E4)`() =
        runTest(dispatcher) {
            val repo = FakeFoodRepository().apply { stockFailure = FoodError.Network() }
            val vm = viewModel(repo)
            advanceUntilIdle()
            vm.openSheet(FoodSheet.STOCK)
            vm.changeStock(StockChange.Consume(BigDecimal.ONE))
            advanceUntilIdle()
            assertTrue(vm.content.canRetrySubmit)
            assertEquals(FoodSheet.STOCK, vm.content.activeSheet)

            repo.stockFailure = null
            vm.retryStockChange()
            advanceUntilIdle()

            assertEquals(2, repo.stockCalls.size)
            assertEquals(repo.stockCalls[0].third, repo.stockCalls[1].third)
            assertNull(vm.content.activeSheet)
        }

    @Test
    fun `changing the sheet input after a failure uses a new key (D6)`() =
        runTest(dispatcher) {
            val repo = FakeFoodRepository().apply { stockFailure = FoodError.Network() }
            val vm = viewModel(repo)
            advanceUntilIdle()
            vm.openSheet(FoodSheet.STOCK)
            vm.changeStock(StockChange.Consume(BigDecimal.ONE))
            advanceUntilIdle()

            vm.onSheetInputChanged()
            vm.changeStock(StockChange.Consume(BigDecimal.ONE))
            advanceUntilIdle()

            assertNotEquals(repo.stockCalls[0].third, repo.stockCalls[1].third)
        }

    @Test
    fun `insufficient stock reloads the lot and keeps the sheet (E3)`() =
        runTest(dispatcher) {
            val repo = FakeFoodRepository().apply { stockFailure = FoodError.InsufficientStock() }
            val vm = viewModel(repo)
            advanceUntilIdle()
            val loadsBefore = repo.detailLoads
            vm.openSheet(FoodSheet.STOCK)
            vm.changeStock(StockChange.Consume(BigDecimal.ONE))
            advanceUntilIdle()

            assertTrue(repo.detailLoads > loadsBefore)
            assertEquals(FoodSheet.STOCK, vm.content.activeSheet)
            assertEquals("Lượng trong tủ vừa thay đổi.", vm.content.sheetError)
        }

    @Test
    fun `invalid input shows inline error without calling the server`() =
        runTest(dispatcher) {
            val repo = FakeFoodRepository()
            val vm = viewModel(repo)
            advanceUntilIdle()
            vm.openSheet(FoodSheet.STOCK)
            vm.changeStock(StockChange.Consume(BigDecimal("5")))

            assertEquals("Chỉ còn 2 hộp — nhập tối đa 2", vm.content.sheetError)
            assertTrue(repo.stockCalls.isEmpty())
        }

    @Test
    fun `discard success updates state from payload and becomes read only`() =
        runTest(dispatcher) {
            val repo = FakeFoodRepository()
            val vm = viewModel(repo)
            advanceUntilIdle()
            vm.openSheet(FoodSheet.DISCARD)
            repo.detail =
                FoodFixtures.detail(
                    food = FoodFixtures.yogurtActive.copy(qty = FoodFixtures.qty("0"), status = FoodStatus.DISCARDED),
                )
            vm.changeStock(StockChange.Discard(DiscardReason.EXPIRED, null))
            advanceUntilIdle()

            assertEquals(
                "EXPIRED",
                repo.stockCalls
                    .single()
                    .second.reason,
            )
            assertFalse(vm.content.canEdit)
            assertEquals(ReadOnlyReason.DISCARDED, vm.content.readOnlyReason)
        }

    @Test
    fun `saving metadata sends only the edit and closes the sheet`() =
        runTest(dispatcher) {
            val repo = FakeFoodRepository()
            val vm = viewModel(repo)
            advanceUntilIdle()
            vm.openSheet(FoodSheet.NAME)
            vm.saveEdit(FoodEdit.Rename("Sữa chua ít đường"))
            advanceUntilIdle()

            assertEquals(listOf<FoodEdit>(FoodEdit.Rename("Sữa chua ít đường")), repo.editCalls)
            assertNull(vm.content.activeSheet)
        }

    @Test
    fun `price sheet does not open once the lot was partly used (Q1)`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository())
            advanceUntilIdle()
            vm.openSheet(FoodSheet.PRICE)
            assertNull(vm.content.activeSheet)
        }

    @Test
    fun `category sheet loads the standard group list (Q5)`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository())
            advanceUntilIdle()
            vm.openSheet(FoodSheet.CATEGORY)
            advanceUntilIdle()
            assertEquals(listOf("Rau củ", "Sữa & chế phẩm", "Khác"), vm.content.categories)
        }

    @Test
    fun `lot that is no longer visible shows not found with back action (E6)`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository().apply { loadFailure = FoodError.NotFound() })
            advanceUntilIdle()
            val error = vm.uiState.value as FoodDetailUiState.Error
            assertEquals("Không tìm thấy thực phẩm này.", error.message)
            assertFalse(error.canRetry)
        }

    @Test
    fun `expired session asks to sign in again (E11)`() =
        runTest(dispatcher) {
            val vm = viewModel(FakeFoodRepository().apply { loadFailure = FoodError.Unauthorized() })
            advanceUntilIdle()
            assertTrue((vm.uiState.value as FoodDetailUiState.Error).requiresSignIn)
        }
}
