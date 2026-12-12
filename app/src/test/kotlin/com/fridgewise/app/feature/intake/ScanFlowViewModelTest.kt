package com.fridgewise.app.feature.intake

import com.fridgewise.app.domain.model.ConfirmScanResult
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.model.PatchField
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanFailureException
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanReviewSummary
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.domain.model.ScanUploadProgress
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.domain.repository.ScanRepository
import com.fridgewise.app.domain.usecase.CancelScanUseCase
import com.fridgewise.app.domain.usecase.ConfirmScanUseCase
import com.fridgewise.app.domain.usecase.GetScanReviewUseCase
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.domain.usecase.RetryScanUseCase
import com.fridgewise.app.domain.usecase.StartScanUseCase
import com.fridgewise.app.domain.usecase.SwitchActiveFridgeUseCase
import com.fridgewise.app.domain.usecase.UpdateScanItemUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanFlowViewModelTest {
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
    fun `ScanEntryViewModel distinguishes NoFridge, ViewerOnly and Ready states`() =
        runTest {
            val emptyRepo = FakeFridgeRepo(emptyList(), null)
            val emptyVm =
                ScanEntryViewModel(
                    LoadFridgeWorkspaceUseCase(emptyRepo),
                    SwitchActiveFridgeUseCase(emptyRepo),
                )
            emptyVm.refreshWorkspace()
            advanceUntilIdle()
            assertTrue(emptyVm.uiState.value is ScanEntryUiState.NoFridge)

            val viewerRepo = FakeFridgeRepo(listOf(Fridge("f1", "Tủ chung", FridgeRole.VIEWER)), "f1")
            val viewerVm =
                ScanEntryViewModel(
                    LoadFridgeWorkspaceUseCase(viewerRepo),
                    SwitchActiveFridgeUseCase(viewerRepo),
                )
            viewerVm.refreshWorkspace()
            advanceUntilIdle()
            assertTrue(viewerVm.uiState.value is ScanEntryUiState.ViewerOnly)

            val editorRepo = FakeFridgeRepo(listOf(Fridge("f1", "Tủ nhà", FridgeRole.EDITOR)), "f1")
            val editorVm =
                ScanEntryViewModel(
                    LoadFridgeWorkspaceUseCase(editorRepo),
                    SwitchActiveFridgeUseCase(editorRepo),
                )
            editorVm.refreshWorkspace()
            advanceUntilIdle()
            assertTrue(editorVm.uiState.value is ScanEntryUiState.Ready)
        }

    @Test
    fun `ScanEntryViewModel switchFridge transitions between Ready and ViewerOnly and reverts on failure`() =
        runTest {
            val fridges =
                listOf(
                    Fridge("f1", "Tủ bếp chính", FridgeRole.OWNER),
                    Fridge("f2", "Tủ gia đình", FridgeRole.VIEWER),
                    Fridge("f3", "Tủ phụ", FridgeRole.EDITOR),
                )
            val repo = FakeFridgeRepo(fridges, "f1")
            val vm =
                ScanEntryViewModel(
                    LoadFridgeWorkspaceUseCase(repo),
                    SwitchActiveFridgeUseCase(repo),
                )
            vm.refreshWorkspace()
            advanceUntilIdle()

            val initial = vm.uiState.value as ScanEntryUiState.Ready
            assertEquals("f1", initial.fridge.id)
            assertEquals(3, initial.fridges.size)

            vm.switchFridge("f2")
            advanceUntilIdle()
            val viewerState = vm.uiState.value as ScanEntryUiState.ViewerOnly
            assertEquals("f2", viewerState.fridge.id)
            assertEquals("f2", repo.lastSetActiveFridgeId)

            vm.switchFridge("f3")
            advanceUntilIdle()
            val readyState = vm.uiState.value as ScanEntryUiState.Ready
            assertEquals("f3", readyState.fridge.id)
            assertEquals("f3", repo.lastSetActiveFridgeId)

            repo.failSetActive = true
            vm.switchFridge("f2")
            advanceUntilIdle()
            val reverted = vm.uiState.value as ScanEntryUiState.Ready
            assertEquals("f3", reverted.fridge.id)
        }

    @Test
    fun `receipt mode collects up to 4 pages before processing while product label starts immediately`() =
        runTest {
            val repo = FakeScanRepo()
            val receiptVm = createViewModel(repo, ScanSourceType.RECEIPT)

            receiptVm.switchMode(ScanSourceType.PRODUCT_LABEL)
            assertEquals(ScanSourceType.PRODUCT_LABEL, receiptVm.uiState.value.sourceType)
            receiptVm.switchMode(ScanSourceType.RECEIPT)

            assertTrue(receiptVm.beginCapture())
            assertTrue(receiptVm.completeCapture(receiptVm.captureGeneration, "uri://page1"))
            assertEquals(ScanFlowStep.SCANNER, receiptVm.uiState.value.step)
            assertEquals(listOf("uri://page1"), receiptVm.uiState.value.capturedUris)

            // Switching mode is locked once a photo has been captured
            receiptVm.switchMode(ScanSourceType.PRODUCT_LABEL)
            assertEquals(ScanSourceType.RECEIPT, receiptVm.uiState.value.sourceType)

            receiptVm.onGalleryImagesSelected(listOf("uri://page2", "uri://page3"))
            assertEquals(3, receiptVm.uiState.value.capturedUris.size)
            receiptVm.removeCapturedUri("uri://page2")
            assertEquals(listOf("uri://page1", "uri://page3"), receiptVm.uiState.value.capturedUris)

            val labelVm = createViewModel(repo, ScanSourceType.PRODUCT_LABEL)
            labelVm.onGalleryImagesSelected(listOf("uri://label1"))
            advanceUntilIdle()
            assertEquals(ScanFlowStep.BRIDGE_CONFIRM, labelVm.uiState.value.step)
            assertNotNull(labelVm.uiState.value.labelForm)
        }

    @Test
    fun `retryProcessing reuses activeScanId without re-uploading images`() =
        runTest {
            val repo =
                FakeScanRepo(
                    failStartWith = ScanFailureException(ScanFailure.ProviderUnavailable("AI đang bận")),
                )
            val vm = createViewModel(repo, ScanSourceType.PRODUCT_LABEL)

            vm.onGalleryImagesSelected(listOf("uri://label1"))
            advanceUntilIdle()

            assertEquals(ScanFlowStep.PROCESSING, vm.uiState.value.step)
            assertEquals("scan-created-1", vm.uiState.value.activeScanId)
            assertTrue(vm.uiState.value.processingError is ScanFailure.ProviderUnavailable)
            assertEquals(1, repo.startCalls)

            repo.failStartWith = null
            vm.retryProcessing()
            advanceUntilIdle()

            assertEquals(1, repo.startCalls)
            assertEquals(1, repo.retryCalls)
            assertEquals(ScanFlowStep.BRIDGE_CONFIRM, vm.uiState.value.step)
        }

    @Test
    fun `confirmBridgeAndPutAway retains Idempotency-Key across retry and honors PUT_AWAY_MIN_MILLIS`() =
        runTest {
            var fakeNow = 10_000L
            val repo =
                FakeScanRepo(
                    failConfirmWith = ScanFailureException(ScanFailure.Network("Mất kết nối")),
                )
            val vm =
                createViewModel(
                    repo = repo,
                    sourceType = ScanSourceType.RECEIPT,
                    clockMillis = { fakeNow },
                    uuidSupplier = { "fixed-idem-key" },
                )

            vm.onGalleryImagesSelected(listOf("uri://r1"))
            vm.submitCapturedPhotos()
            advanceUntilIdle()

            assertEquals(ScanFlowStep.BRIDGE_CONFIRM, vm.uiState.value.step)

            vm.confirmBridgeAndPutAway()
            advanceUntilIdle()

            assertEquals(ScanFlowStep.PUT_AWAY, vm.uiState.value.step)
            assertEquals("Mất kết nối", vm.uiState.value.putAwayError)
            assertEquals("fixed-idem-key", vm.uiState.value.confirmIdempotencyKey)
            assertFalse(vm.uiState.value.isSaved)

            // Retry with network recovered -> must reuse the exact same Idempotency-Key
            repo.failConfirmWith = null
            vm.retryPutAway()
            runCurrent()

            assertEquals(listOf("fixed-idem-key", "fixed-idem-key"), repo.confirmKeys)
            assertFalse(vm.uiState.value.isSaved)

            advanceTimeBy(ScanFlowViewModel.PUT_AWAY_MIN_MILLIS + 50L)
            runCurrent()
            assertTrue(vm.uiState.value.isSaved)
            assertNull(vm.uiState.value.completedMessage)

            advanceTimeBy(ScanFlowViewModel.PUT_AWAY_SUCCESS_MILLIS + 50L)
            runCurrent()
            assertNotNull(vm.uiState.value.completedMessage)
        }

    @Test
    fun `stepReceiptItemQty recalculates totals and updates items`() =
        runTest {
            val repo = FakeScanRepo()
            val vm = createViewModel(repo, ScanSourceType.RECEIPT)

            vm.onGalleryImagesSelected(listOf("uri://r1"))
            vm.submitCapturedPhotos()
            advanceUntilIdle()

            val initialItem =
                vm.uiState.value.review!!
                    .items
                    .first()
            assertEquals(563.0, initialItem.qtyDisplay)
            assertEquals(60185L, initialItem.priceVnd)

            vm.stepReceiptItemQty(initialItem, deltaSteps = 1)
            advanceUntilIdle()

            val steppedItem =
                vm.uiState.value.review!!
                    .items
                    .first()
            assertEquals(663.0, steppedItem.qtyDisplay)
            assertEquals(70875L, steppedItem.priceVnd)
            assertEquals(
                70875L,
                vm.uiState.value.review!!
                    .receiptLineTotalVnd,
            )
            assertEquals(
                70875L - 60185L,
                vm.uiState.value.review!!
                    .reconciliationDeltaVnd,
            )
        }

    private fun createViewModel(
        repo: FakeScanRepo,
        sourceType: ScanSourceType,
        clockMillis: () -> Long = { 10_000L },
        uuidSupplier: () -> String = { "idem-1" },
    ): ScanFlowViewModel =
        ScanFlowViewModel(
            fridgeId = "f-1",
            fridgeName = "Tủ nhà",
            initialSourceType = sourceType,
            startScan = StartScanUseCase(repo),
            retryScan = RetryScanUseCase(repo),
            getScanReview = GetScanReviewUseCase(repo),
            updateScanItem = UpdateScanItemUseCase(repo),
            confirmScan = ConfirmScanUseCase(repo),
            cancelScan = CancelScanUseCase(repo),
            clockMillis = clockMillis,
            uuidSupplier = uuidSupplier,
        )

    private class FakeFridgeRepo(
        private val fridges: List<Fridge>,
        private val activeId: String?,
    ) : FridgeRepository {
        var failSetActive: Boolean = false
        var lastSetActiveFridgeId: String? = activeId

        override suspend fun getFridges(): Result<List<Fridge>> = Result.success(fridges)

        override suspend fun getActiveFridgeId(): Result<String?> = Result.success(lastSetActiveFridgeId)

        override suspend fun setActiveFridgeId(fridgeId: String?): Result<String?> =
            if (failSetActive) {
                Result.failure(IllegalStateException("Không thể đổi tủ"))
            } else {
                lastSetActiveFridgeId = fridgeId
                Result.success(fridgeId)
            }

        override suspend fun createFridge(
            name: String,
            idempotencyKey: String,
        ): Result<Fridge> = throw UnsupportedOperationException()

        override suspend fun renameFridge(
            fridgeId: String,
            name: String,
        ): Result<Fridge> = throw UnsupportedOperationException()

        override suspend fun joinFridgeByInviteCode(inviteCode: String): Result<JoinFridgeResult> =
            throw UnsupportedOperationException()

        override suspend fun getInviteCode(fridgeId: String): Result<FridgeInviteCode> =
            throw UnsupportedOperationException()

        override suspend fun rotateInviteCode(
            fridgeId: String,
            ttlDays: Int,
        ): Result<FridgeInviteCode> = throw UnsupportedOperationException()
    }

    private class FakeScanRepo(
        var failStartWith: Throwable? = null,
        var failConfirmWith: Throwable? = null,
    ) : ScanRepository {
        var startCalls = 0
        var retryCalls = 0
        val confirmKeys = mutableListOf<String>()

        override suspend fun startScan(
            fridgeId: String,
            sourceType: ScanSourceType,
            imageUris: List<String>,
            onScanCreated: (String) -> Unit,
            onProgress: (ScanUploadProgress) -> Unit,
        ): Result<ScanReview> {
            startCalls++
            onScanCreated("scan-created-1")
            failStartWith?.let { return Result.failure(it) }
            return Result.success(sampleReview(sourceType))
        }

        override suspend fun retryScan(
            scanId: String,
            onProgress: (ScanUploadProgress) -> Unit,
        ): Result<ScanReview> {
            retryCalls++
            failStartWith?.let { return Result.failure(it) }
            return Result.success(sampleReview(ScanSourceType.PRODUCT_LABEL))
        }

        override suspend fun getScanReview(scanId: String): Result<ScanReview> =
            Result.success(sampleReview(ScanSourceType.RECEIPT))

        override suspend fun updateScanItem(
            scanId: String,
            itemId: String,
            patch: ScanItemPatch,
        ): Result<ScanItem> {
            val base = sampleItem().copy(id = itemId)
            return Result.success(
                base.copy(
                    qtyDisplay = (patch.qtyDisplay as? PatchField.Value)?.value ?: base.qtyDisplay,
                    priceVnd = (patch.priceVnd as? PatchField.Value)?.value ?: base.priceVnd,
                    reviewStatus =
                        (patch.reviewStatus as? PatchField.Value)?.value
                            ?: ScanItemReviewStatus.APPROVED,
                ),
            )
        }

        override suspend fun confirmScan(
            scanId: String,
            idempotencyKey: String,
        ): Result<ConfirmScanResult> {
            confirmKeys.add(idempotencyKey)
            failConfirmWith?.let { return Result.failure(it) }
            return Result.success(
                ConfirmScanResult(
                    scanId = scanId,
                    status = ScanStatus.CONFIRMED,
                    createdCount = 1,
                    createdFoodIds = listOf("food-1"),
                ),
            )
        }

        override suspend fun cancelScan(scanId: String): Result<Unit> = Result.success(Unit)

        private fun sampleItem() =
            ScanItem(
                id = "item-1",
                lineNumber = 1,
                ingredientId = "ing-1",
                ingredientName = "Thịt ba chỉ",
                rawName = "Thịt ba rọi MEATDeli",
                name = "Thịt ba chỉ",
                qtyDisplay = 563.0,
                unitDisplay = "g",
                qtyBase = 563.0,
                baseUnit = "g",
                conversionStatus = ScanConversionStatus.EXACT,
                expiryDate = "2026-12-05",
                expirySource = ScanExpirySource.LABEL,
                purchasedAt = null,
                unitPriceVnd = 106900,
                priceVnd = 60185,
                sourceType = ScanSourceType.PRODUCT_LABEL,
                matchStatus = ScanItemMatchStatus.AUTO_MATCHED,
                reviewStatus = ScanItemReviewStatus.APPROVED,
                skipReason = null,
                auditFlags = emptyList(),
                confidenceScore = 0.96,
            )

        private fun sampleReview(sourceType: ScanSourceType) =
            ScanReview(
                id = "scan-created-1",
                fridgeId = "f-1",
                sourceType = sourceType,
                status = ScanStatus.NEEDS_REVIEW,
                billStoragePath = "f-1/scan-created-1/page_01.jpg",
                billStoragePaths = listOf("f-1/scan-created-1/page_01.jpg"),
                merchant = "MEATDeli",
                purchasedAt = null,
                receiptSubtotalVnd = null,
                receiptDiscountVnd = null,
                receiptLineTotalVnd = 60185,
                receiptTotalVnd = 60185,
                ocrVersion = "azure:prebuilt-receipt",
                errorMessage = null,
                confirmedAt = null,
                createdAt = "",
                reconciliationDeltaVnd = 0,
                summary = ScanReviewSummary(1, 0, 1, 0),
                items = listOf(sampleItem()),
            )
    }
}
