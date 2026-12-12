package com.fridgewise.app.domain.usecase

import com.fridgewise.app.domain.model.ConfirmScanResult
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
import com.fridgewise.app.domain.repository.ScanRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanUseCasesTest {
    @Test
    fun `StartScanUseCase validates fridgeId and image count for RECEIPT and PRODUCT_LABEL`() =
        runTest {
            val repo = RecordingScanRepository()
            val useCase = StartScanUseCase(repo)

            val missingFridge = useCase("", ScanSourceType.RECEIPT, listOf("uri://1"))
            assertTrue((missingFridge.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val emptyReceipt = useCase("f-1", ScanSourceType.RECEIPT, emptyList())
            assertTrue((emptyReceipt.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val tooManyReceipt =
                useCase("f-1", ScanSourceType.RECEIPT, listOf("u1", "u2", "u3", "u4", "u5"))
            assertTrue((tooManyReceipt.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val multipleLabels =
                useCase("f-1", ScanSourceType.PRODUCT_LABEL, listOf("u1", "u2"))
            assertTrue((multipleLabels.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val validReceipt = useCase("f-1", ScanSourceType.RECEIPT, listOf("u1", "u2"))
            assertTrue(validReceipt.isSuccess)
            assertEquals(1, repo.startScanCalls)

            val validLabel = useCase("f-1", ScanSourceType.PRODUCT_LABEL, listOf("u1"))
            assertTrue(validLabel.isSuccess)
            assertEquals(2, repo.startScanCalls)
        }

    @Test
    fun `UpdateScanItemUseCase trims name, rejects invalid qty or empty patch`() =
        runTest {
            val repo = RecordingScanRepository()
            val useCase = UpdateScanItemUseCase(repo)

            val emptyPatch = useCase("s-1", "i-1", ScanItemPatch())
            assertTrue((emptyPatch.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val blankName = useCase("s-1", "i-1", ScanItemPatch(name = PatchField.Value("   ")))
            assertTrue((blankName.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val zeroQty = useCase("s-1", "i-1", ScanItemPatch(qtyDisplay = PatchField.Value(0.0)))
            assertTrue((zeroQty.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val negativePrice = useCase("s-1", "i-1", ScanItemPatch(priceVnd = PatchField.Value(-1L)))
            assertTrue((negativePrice.exceptionOrNull() as ScanFailureException).failure is ScanFailure.Validation)

            val valid =
                useCase(
                    "s-1",
                    "i-1",
                    ScanItemPatch(
                        name = PatchField.Value("  Thịt ba chỉ  "),
                        qtyDisplay = PatchField.Value(563.0),
                    ),
                )
            assertTrue(valid.isSuccess)
            assertEquals(PatchField.Value("Thịt ba chỉ"), repo.lastPatch?.name)
        }

    @Test
    fun `ConfirmScanUseCase, RetryScanUseCase, GetScanReviewUseCase and CancelScanUseCase validate ids`() =
        runTest {
            val repo = RecordingScanRepository()
            val confirm = ConfirmScanUseCase(repo)
            val retry = RetryScanUseCase(repo)
            val get = GetScanReviewUseCase(repo)
            val cancel = CancelScanUseCase(repo)

            assertTrue(confirm("s-1", "").isFailure)
            assertTrue(confirm("s-1", "x".repeat(129)).isFailure)
            assertTrue(confirm("s-1", "idem-1").isSuccess)
            assertEquals("idem-1", repo.lastIdempotencyKey)

            assertTrue(retry(" ").isFailure)
            assertTrue(retry("s-1").isSuccess)

            assertTrue(get(" ").isFailure)
            assertTrue(get("s-1").isSuccess)

            assertTrue(cancel(" ").isFailure)
            assertTrue(cancel("s-1").isSuccess)
            assertEquals(1, repo.cancelCalls)
        }

    private class RecordingScanRepository : ScanRepository {
        var startScanCalls = 0
        var cancelCalls = 0
        var lastPatch: ScanItemPatch? = null
        var lastIdempotencyKey: String? = null

        override suspend fun startScan(
            fridgeId: String,
            sourceType: ScanSourceType,
            imageUris: List<String>,
            onScanCreated: (String) -> Unit,
            onProgress: (ScanUploadProgress) -> Unit,
        ): Result<ScanReview> {
            startScanCalls++
            onScanCreated("scan-1")
            return Result.success(sampleReview(sourceType))
        }

        override suspend fun retryScan(
            scanId: String,
            onProgress: (ScanUploadProgress) -> Unit,
        ): Result<ScanReview> = Result.success(sampleReview(ScanSourceType.RECEIPT))

        override suspend fun getScanReview(scanId: String): Result<ScanReview> =
            Result.success(sampleReview(ScanSourceType.RECEIPT))

        override suspend fun updateScanItem(
            scanId: String,
            itemId: String,
            patch: ScanItemPatch,
        ): Result<ScanItem> {
            lastPatch = patch
            return Result.success(sampleItem())
        }

        override suspend fun confirmScan(
            scanId: String,
            idempotencyKey: String,
        ): Result<ConfirmScanResult> {
            lastIdempotencyKey = idempotencyKey
            return Result.success(
                ConfirmScanResult(
                    scanId = scanId,
                    status = ScanStatus.CONFIRMED,
                    createdCount = 1,
                    createdFoodIds = listOf("food-1"),
                ),
            )
        }

        override suspend fun cancelScan(scanId: String): Result<Unit> {
            cancelCalls++
            return Result.success(Unit)
        }

        private fun sampleItem() =
            ScanItem(
                id = "i-1",
                lineNumber = 1,
                ingredientId = null,
                ingredientName = null,
                rawName = "Thịt",
                name = "Thịt",
                qtyDisplay = 563.0,
                unitDisplay = "g",
                qtyBase = 563.0,
                baseUnit = "g",
                conversionStatus = ScanConversionStatus.EXACT,
                expiryDate = null,
                expirySource = ScanExpirySource.NONE,
                purchasedAt = null,
                unitPriceVnd = 106900,
                priceVnd = 60185,
                sourceType = ScanSourceType.RECEIPT,
                matchStatus = ScanItemMatchStatus.AUTO_MATCHED,
                reviewStatus = ScanItemReviewStatus.APPROVED,
                skipReason = null,
                auditFlags = emptyList(),
                confidenceScore = 0.95,
            )

        private fun sampleReview(sourceType: ScanSourceType) =
            ScanReview(
                id = "scan-1",
                fridgeId = "f-1",
                sourceType = sourceType,
                status = ScanStatus.NEEDS_REVIEW,
                billStoragePath = "f-1/scan-1/page_01.jpg",
                billStoragePaths = listOf("f-1/scan-1/page_01.jpg"),
                merchant = "WinMart+",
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
