package com.fridgewise.app.data

import com.fridgewise.app.data.media.ReceiptImageProcessor
import com.fridgewise.app.data.remote.ReceiptStorageUploader
import com.fridgewise.app.data.remote.ScanApiService
import com.fridgewise.app.data.remote.dto.ApiSuccessEnvelope
import com.fridgewise.app.data.remote.dto.ConfirmScanResultDto
import com.fridgewise.app.data.remote.dto.CreateScanRequestDto
import com.fridgewise.app.data.remote.dto.ScanItemDto
import com.fridgewise.app.data.remote.dto.ScanRecordDto
import com.fridgewise.app.data.remote.dto.ScanReviewDto
import com.fridgewise.app.data.remote.dto.ScanReviewSummaryDto
import com.fridgewise.app.data.remote.dto.toJsonObject
import com.fridgewise.app.domain.model.PatchField
import com.fridgewise.app.domain.model.ProcessedImagePayload
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanFailureException
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanProgressStage
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanUploadProgress
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ScanRepositoryImplTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = true
        }

    @Test
    fun `startScan processes and uploads ordered pages, emits progress, calls createScan then processScan`() =
        runTest {
            val api = FakeScanApiService()
            val uploader = RecordingUploader()
            val processor = FakeImageProcessor()
            val repo = ScanRepositoryImpl(api, processor, uploader, json) { "scan-uuid-1" }

            var createdScanId: String? = null
            val stages = mutableListOf<ScanUploadProgress>()

            val result =
                repo.startScan(
                    fridgeId = "fridge-1",
                    sourceType = ScanSourceType.RECEIPT,
                    imageUris = listOf("uri://1", "uri://2"),
                    onScanCreated = { createdScanId = it },
                    onProgress = { stages.add(it) },
                )

            assertTrue(result.isSuccess)
            assertEquals("scan-uuid-1", createdScanId)
            assertEquals(
                listOf("fridge-1/scan-uuid-1/page_01.jpg", "fridge-1/scan-uuid-1/page_02.jpg"),
                uploader.uploadedPaths,
            )
            assertEquals(
                listOf("fridge-1/scan-uuid-1/page_01.jpg", "fridge-1/scan-uuid-1/page_02.jpg"),
                api.lastCreateBody?.billStoragePaths,
            )
            assertEquals(
                listOf(
                    ScanUploadProgress(ScanProgressStage.OPTIMIZING_AND_UPLOADING, 1, 2),
                    ScanUploadProgress(ScanProgressStage.OPTIMIZING_AND_UPLOADING, 2, 2),
                    ScanUploadProgress(ScanProgressStage.READING_WITH_AI, 2, 2),
                    ScanUploadProgress(ScanProgressStage.AUDITING_AND_MATCHING, 2, 2),
                ),
                stages,
            )
        }

    @Test
    fun `processScan returning status FAILED with NO_ITEMS_DETECTED maps to ScanFailure NoItemsDetected`() =
        runTest {
            val api =
                FakeScanApiService(
                    processResponse =
                        sampleReviewDto(
                            status = "FAILED",
                            errorMessage = "NO_ITEMS_DETECTED",
                            items = emptyList(),
                        ),
                )
            val repo = ScanRepositoryImpl(api, FakeImageProcessor(), RecordingUploader(), json) { "scan-1" }

            val result = repo.retryScan("scan-1")

            assertTrue(result.isFailure)
            val failure = (result.exceptionOrNull() as ScanFailureException).failure
            assertTrue(failure is ScanFailure.NoItemsDetected)
        }

    @Test
    fun `maps HTTP 401, 403, 409 processing, 409 confirmed, 429 quota, 503 and IOException to typed ScanFailure`() =
        runTest {
            val cases =
                listOf(
                    httpError(401, """{"success":false,"error":{"code":"UNAUTHORIZED","message":"Hết phiên"}}""") to
                        ScanFailure.Unauthorized::class.java,
                    httpError(403, """{"success":false,"error":{"code":"FORBIDDEN","message":"Chỉ xem"}}""") to
                        ScanFailure.Forbidden::class.java,
                    httpError(
                        409,
                        """{"success":false,"error":{"code":"CONFLICT","message":"Đang xử lý","details":{"reason":"SCAN_ALREADY_PROCESSING"}}}""",
                    ) to ScanFailure.AlreadyProcessing::class.java,
                    httpError(
                        409,
                        """{"success":false,"error":{"code":"CONFLICT","message":"Đã nhập","details":{"reason":"SCAN_ALREADY_CONFIRMED"}}}""",
                    ) to ScanFailure.AlreadyConfirmed::class.java,
                    httpError(
                        429,
                        """{"success":false,"error":{"code":"RATE_LIMITED","message":"Hết lượt","details":{"reason":"SCAN_DAILY_QUOTA_EXCEEDED"}}}""",
                    ) to ScanFailure.QuotaExceeded::class.java,
                    httpError(
                        503,
                        """{"success":false,"error":{"code":"SERVICE_UNAVAILABLE","message":"Quá tải"}}""",
                    ) to
                        ScanFailure.ProviderUnavailable::class.java,
                )

            cases.forEach { (exception, expectedClass) ->
                val api = FakeScanApiService(processException = exception)
                val repo = ScanRepositoryImpl(api, FakeImageProcessor(), RecordingUploader(), json) { "s1" }
                val res = repo.retryScan("s1")
                val failure = (res.exceptionOrNull() as ScanFailureException).failure
                assertTrue(
                    "Expected ${expectedClass.simpleName} but got ${failure::class.simpleName}",
                    expectedClass.isInstance(failure),
                )
            }

            val networkApi = FakeScanApiService(processException = IOException("network down"))
            val networkRepo = ScanRepositoryImpl(networkApi, FakeImageProcessor(), RecordingUploader(), json) { "s1" }
            val networkFailure = (networkRepo.retryScan("s1").exceptionOrNull() as ScanFailureException).failure
            assertTrue(networkFailure is ScanFailure.Network)
        }

    @Test
    fun `ScanItemPatch toJsonObject omits Unchanged fields and preserves explicit JsonNull`() {
        val patch =
            ScanItemPatch(
                name = PatchField.Value("Thịt heo"),
                expiryDate = PatchField.Value(null),
                skipReason = PatchField.Value(null),
            )
        val obj = patch.toJsonObject()
        assertEquals(JsonPrimitive("Thịt heo"), obj["name"])
        assertEquals(JsonNull, obj["expiry_date"])
        assertEquals(JsonNull, obj["skip_reason"])
        assertFalse(obj.containsKey("qty_display"))
        assertFalse(obj.containsKey("location"))
    }

    private fun httpError(
        code: Int,
        body: String,
    ): HttpException =
        HttpException(
            Response.error<Any>(
                code,
                body.toResponseBody("application/json".toMediaType()),
            ),
        )

    private class FakeImageProcessor : ReceiptImageProcessor {
        override suspend fun process(uriString: String): ProcessedImagePayload =
            ProcessedImagePayload(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg", fileExtension = "jpg")
    }

    private class RecordingUploader : ReceiptStorageUploader {
        val uploadedPaths = mutableListOf<String>()

        override suspend fun uploadReceiptImage(
            storagePath: String,
            bytes: ByteArray,
            contentType: String,
        ) {
            uploadedPaths.add(storagePath)
        }
    }

    private class FakeScanApiService(
        private val processResponse: ScanReviewDto = sampleReviewDto(),
        private val processException: Throwable? = null,
    ) : ScanApiService {
        var lastCreateBody: CreateScanRequestDto? = null

        override suspend fun createScan(
            fridgeId: String,
            body: CreateScanRequestDto,
        ): ApiSuccessEnvelope<ScanRecordDto> {
            lastCreateBody = body
            return ApiSuccessEnvelope(
                success = true,
                data =
                    ScanRecordDto(
                        id = body.id,
                        fridgeId = fridgeId,
                        sourceType = body.sourceType,
                        status = "UPLOADED",
                        billStoragePaths = body.billStoragePaths,
                    ),
            )
        }

        override suspend fun processScan(scanId: String): ApiSuccessEnvelope<ScanReviewDto> {
            processException?.let { throw it }
            return ApiSuccessEnvelope(success = true, data = processResponse)
        }

        override suspend fun getScan(scanId: String): ApiSuccessEnvelope<ScanReviewDto> =
            ApiSuccessEnvelope(success = true, data = processResponse)

        override suspend fun updateScanItem(
            scanId: String,
            itemId: String,
            body: JsonObject,
        ): ApiSuccessEnvelope<ScanItemDto> = ApiSuccessEnvelope(success = true, data = sampleItemDto())

        override suspend fun confirmScan(
            scanId: String,
            idempotencyKey: String,
        ): ApiSuccessEnvelope<ConfirmScanResultDto> =
            ApiSuccessEnvelope(
                success = true,
                data = ConfirmScanResultDto(scanId = scanId, status = "CONFIRMED", createdCount = 1),
            )

        override suspend fun cancelScan(scanId: String): ApiSuccessEnvelope<ScanRecordDto> =
            ApiSuccessEnvelope(
                success = true,
                data = ScanRecordDto(id = scanId, fridgeId = "f1", sourceType = "RECEIPT", status = "CANCELLED"),
            )
    }

    companion object {
        private fun sampleItemDto() =
            ScanItemDto(
                id = "item-1",
                lineNumber = 1,
                rawName = "Thịt ba chỉ",
                name = "Thịt ba chỉ",
                qtyDisplay = 563.0,
                unitDisplay = "g",
                reviewStatus = "APPROVED",
            )

        private fun sampleReviewDto(
            status: String = "NEEDS_REVIEW",
            errorMessage: String? = null,
            items: List<ScanItemDto> = listOf(sampleItemDto()),
        ) = ScanReviewDto(
            id = "scan-uuid-1",
            fridgeId = "fridge-1",
            sourceType = "RECEIPT",
            status = status,
            errorMessage = errorMessage,
            summary = ScanReviewSummaryDto(items.size, 0, items.size, 0),
            items = items,
        )
    }
}
