package com.fridgewise.app.feature.report

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.NoAccessibleFridgesException
import com.fridgewise.app.feature.report.domain.CategoryBreakdownItem
import com.fridgewise.app.feature.report.domain.FridgeReport
import com.fridgewise.app.feature.report.domain.PreviousPeriodTotals
import com.fridgewise.app.feature.report.domain.ReportBucketUnit
import com.fridgewise.app.feature.report.domain.ReportCategoryMode
import com.fridgewise.app.feature.report.domain.ReportLotSummary
import com.fridgewise.app.feature.report.domain.ReportPeriod
import com.fridgewise.app.feature.report.domain.ReportRepository
import com.fridgewise.app.feature.report.domain.ReportTimeBucket
import com.fridgewise.app.feature.report.domain.WasteHealthLevel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads default month report and selects latest active time bucket`() =
        runTest(dispatcher) {
            val viewModel = ReportViewModel(FakeReportRepository { period -> sampleReport(period) })
            viewModel.refresh()
            advanceUntilIdle()

            val state = viewModel.uiState.value as ReportUiState.Content
            assertEquals(ReportPeriod.MONTH, state.selectedPeriod)
            assertEquals(ReportCategoryMode.CONSUMED, state.selectedCategoryMode)
            // Index 1 is the latest bucket with activity (index 2 is 0)
            assertEquals(1, state.selectedBucketIndex)
            assertFalse(state.isRefreshing)
            assertFalse(state.isPeriodLoading)
        }

    @Test
    fun `switching period keeps previous content while loading then updates`() =
        runTest(dispatcher) {
            val pendingWeek = CompletableDeferred<FridgeReport>()
            val repo =
                FakeReportRepository { period ->
                    if (period == ReportPeriod.WEEK) {
                        pendingWeek.await()
                    } else {
                        sampleReport(period)
                    }
                }
            val viewModel = ReportViewModel(repo)
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.selectPeriod(ReportPeriod.WEEK)
            runCurrent()

            val loadingState = viewModel.uiState.value as ReportUiState.Content
            assertTrue(loadingState.isPeriodLoading)
            assertEquals(ReportPeriod.WEEK, loadingState.selectedPeriod)
            assertEquals(ReportPeriod.MONTH, loadingState.report.period)

            pendingWeek.complete(sampleReport(ReportPeriod.WEEK))
            advanceUntilIdle()

            val loadedState = viewModel.uiState.value as ReportUiState.Content
            assertFalse(loadedState.isPeriodLoading)
            assertEquals(ReportPeriod.WEEK, loadedState.report.period)
        }

    @Test
    fun `switching category mode clears selected category and bucket selection clamps`() =
        runTest(dispatcher) {
            val viewModel = ReportViewModel(FakeReportRepository { sampleReport(it) })
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.selectCategory("Thịt & Cá")
            assertEquals("Thịt & Cá", (viewModel.uiState.value as ReportUiState.Content).selectedCategoryName)

            // Toggle same category off
            viewModel.selectCategory("Thịt & Cá")
            assertNull((viewModel.uiState.value as ReportUiState.Content).selectedCategoryName)

            viewModel.selectCategory("Rau củ")
            viewModel.selectCategoryMode(ReportCategoryMode.WASTED)
            val afterMode = viewModel.uiState.value as ReportUiState.Content
            assertEquals(ReportCategoryMode.WASTED, afterMode.selectedCategoryMode)
            assertNull(afterMode.selectedCategoryName)

            viewModel.selectBucket(99)
            assertEquals(2, (viewModel.uiState.value as ReportUiState.Content).selectedBucketIndex)

            viewModel.selectBucket(-5)
            assertEquals(0, (viewModel.uiState.value as ReportUiState.Content).selectedBucketIndex)
        }

    @Test
    fun `zero values never divide by zero and report healthy metrics`() {
        val zeroReport =
            FridgeReport(
                fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
                period = ReportPeriod.ALL,
                asOfDate = LocalDate.of(2026, 12, 12),
                totalPurchasedVnd = 0L,
                totalConsumedVnd = 0L,
                totalDiscardedVnd = 0L,
                activeExpiredValueVnd = 0L,
                lotSummary = ReportLotSummary(0, 0, 0, 0),
                categoryDistribution = emptyList(),
                consumedCategories = emptyList(),
                wastedCategories = emptyList(),
                recentWasteItems = emptyList(),
                bucketUnit = ReportBucketUnit.MONTH,
                timeSeries = emptyList(),
                previousPeriod = PreviousPeriodTotals(0L, 0L, 0L),
            )

        assertEquals(0L, zeroReport.totalWastedVnd)
        assertEquals(0f, zeroReport.wasteRatePercent, 0.001f)
        assertEquals(WasteHealthLevel.HEALTHY, zeroReport.wasteHealthLevel)
        assertNull(zeroReport.purchaseDeltaPercent)
        assertEquals(0, zeroReport.utilizationPercent)
        assertFalse(zeroReport.hasAnyActivity)
    }

    @Test
    fun `handles unauthorized 401 and network errors and no accessible fridges`() =
        runTest(dispatcher) {
            val noFridgeVm = ReportViewModel(FakeReportRepository { throw NoAccessibleFridgesException() })
            noFridgeVm.refresh()
            advanceUntilIdle()
            assertEquals(ReportUiState.EmptyNoFridges, noFridgeVm.uiState.value)

            val unauthVm = ReportViewModel(FakeReportRepository { throw FridgeError.Unauthorized("Hết phiên") })
            unauthVm.refresh()
            advanceUntilIdle()
            val unauthState = unauthVm.uiState.value as ReportUiState.Error
            assertTrue(unauthState.requiresSignIn)
            assertEquals("Hết phiên", unauthState.message)

            val networkVm = ReportViewModel(FakeReportRepository { throw FridgeError.Network("Mất mạng") })
            networkVm.refresh()
            advanceUntilIdle()
            val networkState = networkVm.uiState.value as ReportUiState.Error
            assertFalse(networkState.requiresSignIn)
            assertEquals("Mất mạng", networkState.message)
        }

    private class FakeReportRepository(
        private val loader: suspend (ReportPeriod) -> FridgeReport,
    ) : ReportRepository {
        override suspend fun loadReport(period: ReportPeriod): FridgeReport = loader(period)
    }

    private fun sampleReport(period: ReportPeriod): FridgeReport =
        FridgeReport(
            fridge = Fridge("f1", "Tủ bếp", FridgeRole.OWNER),
            period = period,
            asOfDate = LocalDate.of(2026, 12, 12),
            totalPurchasedVnd = 1_000_000L,
            totalConsumedVnd = 750_000L,
            totalDiscardedVnd = 120_000L,
            activeExpiredValueVnd = 80_000L,
            lotSummary = ReportLotSummary(10, 2, 1, 0),
            categoryDistribution = emptyList(),
            consumedCategories =
                listOf(
                    CategoryBreakdownItem("Thịt & Cá", 5, 3, 500_000L, 66.7),
                    CategoryBreakdownItem("Rau củ", 4, 3, 250_000L, 33.3),
                ),
            wastedCategories = emptyList(),
            recentWasteItems = emptyList(),
            bucketUnit = ReportBucketUnit.WEEK,
            timeSeries =
                listOf(
                    ReportTimeBucket("2026-W48", "23/11", 400_000L, 300_000L, 50_000L),
                    ReportTimeBucket("2026-W49", "30/11", 600_000L, 450_000L, 70_000L),
                    ReportTimeBucket("2026-W50", "07/12", 0L, 0L, 0L),
                ),
            previousPeriod = PreviousPeriodTotals(800_000L, 600_000L, 100_000L),
        )
}
