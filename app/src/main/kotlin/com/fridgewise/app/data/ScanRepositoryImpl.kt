package com.fridgewise.app.data

import com.fridgewise.app.data.media.ReceiptImageProcessor
import com.fridgewise.app.data.remote.ReceiptStorageUploader
import com.fridgewise.app.data.remote.ScanApiService
import com.fridgewise.app.data.remote.buildReceiptStoragePath
import com.fridgewise.app.data.remote.dto.ApiErrorEnvelope
import com.fridgewise.app.data.remote.dto.CreateScanRequestDto
import com.fridgewise.app.data.remote.dto.toDomain
import com.fridgewise.app.data.remote.dto.toJsonObject
import com.fridgewise.app.domain.model.ConfirmScanResult
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanFailureException
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanProgressStage
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.domain.model.ScanUploadProgress
import com.fridgewise.app.domain.repository.ScanRepository
import com.fridgewise.app.feature.ingredient.IngredientImageLookup
import com.fridgewise.app.feature.ingredient.IngredientImageResolver
import com.fridgewise.app.feature.ingredient.NoOpIngredientImageLookup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScanRepositoryImpl internal constructor(
    private val api: ScanApiService,
    private val imageProcessor: ReceiptImageProcessor,
    private val storageUploader: ReceiptStorageUploader,
    private val json: Json,
    private val ingredientImageLookup: IngredientImageLookup = NoOpIngredientImageLookup,
    private val uuidSupplier: () -> String,
) : ScanRepository {
    @Inject
    constructor(
        api: ScanApiService,
        imageProcessor: ReceiptImageProcessor,
        storageUploader: ReceiptStorageUploader,
        json: Json,
        ingredientImageResolver: IngredientImageResolver,
    ) : this(
        api = api,
        imageProcessor = imageProcessor,
        storageUploader = storageUploader,
        json = json,
        ingredientImageLookup = ingredientImageResolver,
        uuidSupplier = { UUID.randomUUID().toString() },
    )

    override suspend fun startScan(
        fridgeId: String,
        sourceType: ScanSourceType,
        imageUris: List<String>,
        onScanCreated: (String) -> Unit,
        onProgress: (ScanUploadProgress) -> Unit,
    ): Result<ScanReview> =
        runScanCall {
            val scanId = uuidSupplier()
            val totalPages = imageUris.size
            val uploadedPaths = ArrayList<String>(totalPages)

            imageUris.forEachIndexed { index, uri ->
                onProgress(
                    ScanUploadProgress(
                        stage = ScanProgressStage.OPTIMIZING_AND_UPLOADING,
                        currentPage = index + 1,
                        totalPages = totalPages,
                    ),
                )
                val processed = imageProcessor.process(uri)
                val storagePath =
                    buildReceiptStoragePath(
                        fridgeId = fridgeId,
                        scanId = scanId,
                        pageIndex = index,
                        fileExtension = processed.fileExtension,
                    )
                storageUploader.uploadReceiptImage(
                    storagePath = storagePath,
                    bytes = processed.bytes,
                    contentType = processed.mimeType,
                )
                uploadedPaths.add(storagePath)
            }

            api.createScan(
                fridgeId = fridgeId,
                body =
                    CreateScanRequestDto(
                        id = scanId,
                        sourceType = sourceType.name,
                        billStoragePaths = uploadedPaths,
                        billStoragePath = uploadedPaths.first(),
                    ),
            )
            onScanCreated(scanId)

            processAndValidate(scanId = scanId, totalPages = totalPages, onProgress = onProgress)
        }

    override suspend fun retryScan(
        scanId: String,
        onProgress: (ScanUploadProgress) -> Unit,
    ): Result<ScanReview> =
        runScanCall {
            processAndValidate(scanId = scanId, totalPages = 1, onProgress = onProgress)
        }

    override suspend fun getScanReview(scanId: String): Result<ScanReview> =
        runScanCall {
            enrichReviewImages(api.getScan(scanId).data.toDomain())
        }

    override suspend fun updateScanItem(
        scanId: String,
        itemId: String,
        patch: ScanItemPatch,
    ): Result<ScanItem> =
        runScanCall {
            enrichItemImage(
                api.updateScanItem(scanId = scanId, itemId = itemId, body = patch.toJsonObject()).data.toDomain(),
            )
        }

    override suspend fun confirmScan(
        scanId: String,
        idempotencyKey: String,
    ): Result<ConfirmScanResult> =
        runScanCall {
            api.confirmScan(scanId = scanId, idempotencyKey = idempotencyKey).data.toDomain()
        }

    override suspend fun cancelScan(scanId: String): Result<Unit> =
        runScanCall {
            api.cancelScan(scanId)
            Unit
        }

    private suspend fun processAndValidate(
        scanId: String,
        totalPages: Int,
        onProgress: (ScanUploadProgress) -> Unit,
    ): ScanReview {
        onProgress(
            ScanUploadProgress(
                stage = ScanProgressStage.READING_WITH_AI,
                currentPage = totalPages,
                totalPages = totalPages,
            ),
        )
        val review = api.processScan(scanId).data.toDomain()
        if (review.status == ScanStatus.FAILED) {
            if (review.errorMessage == "NO_ITEMS_DETECTED") {
                throw ScanFailureException(
                    ScanFailure.NoItemsDetected(
                        "Không đọc được mặt hàng nào trên ảnh. Hãy đặt hóa đơn hoặc tem phẳng, đủ sáng rồi thử lại.",
                    ),
                )
            }
            throw ScanFailureException(
                ScanFailure.ProviderUnavailable(
                    "AI chưa thể đọc ảnh này. Vui lòng thử xử lý lại.",
                ),
            )
        }
        onProgress(
            ScanUploadProgress(
                stage = ScanProgressStage.AUDITING_AND_MATCHING,
                currentPage = totalPages,
                totalPages = totalPages,
            ),
        )
        return enrichReviewImages(review)
    }

    private suspend fun enrichReviewImages(review: ScanReview): ScanReview {
        if (review.items.none { it.imageUrl == null }) return review
        return review.copy(items = review.items.map { enrichItemImage(it) })
    }

    private suspend fun enrichItemImage(item: ScanItem): ScanItem {
        if (item.imageUrl != null) return item
        val resolved =
            ingredientImageLookup.resolve(
                ingredientId = item.ingredientId,
                names = listOfNotNull(item.ingredientName, item.name, item.rawName),
            ) ?: return item
        return item.copy(
            imageUrl = resolved.imageUrl,
            imageAsset = item.imageAsset ?: resolved.imageAsset,
        )
    }

    private suspend fun <T> runScanCall(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: ScanFailureException) {
            Result.failure(e)
        } catch (e: HttpException) {
            Result.failure(ScanFailureException(mapHttpException(e), e))
        } catch (e: SocketTimeoutException) {
            Result.failure(
                ScanFailureException(
                    ScanFailure.ProviderUnavailable(
                        message = "Quá thời gian chờ AI xử lý ảnh. Bạn có thể bấm thử lại ngay.",
                        isTimeout = true,
                    ),
                    e,
                ),
            )
        } catch (e: IOException) {
            Result.failure(
                ScanFailureException(
                    ScanFailure.Network("Không thể kết nối máy chủ. Vui lòng kiểm tra mạng và thử lại."),
                    e,
                ),
            )
        } catch (e: Exception) {
            Result.failure(
                ScanFailureException(
                    ScanFailure.Unknown("Đã xảy ra lỗi không mong muốn. Vui lòng thử lại."),
                    e,
                ),
            )
        }

    private fun mapHttpException(exception: HttpException): ScanFailure {
        val rawBody = exception.response()?.errorBody()?.string()
        val parsed =
            rawBody?.let {
                runCatching { json.decodeFromString<ApiErrorEnvelope>(it) }.getOrNull()
            }
        val code = parsed?.error?.code
        val serverMessage = parsed?.error?.message?.takeIf { it.isNotBlank() }
        val reason =
            runCatching {
                parsed
                    ?.error
                    ?.details
                    ?.jsonObject
                    ?.get("reason")
                    ?.jsonPrimitive
                    ?.content
            }.getOrNull()

        return when {
            exception.code() == 401 || code == "UNAUTHORIZED" -> {
                ScanFailure.Unauthorized(
                    serverMessage ?: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
                )
            }

            exception.code() == 403 || code == "FORBIDDEN" -> {
                ScanFailure.Forbidden(
                    serverMessage ?: "Bạn chỉ có quyền Xem trên tủ này nên không thể quét nhập thực phẩm.",
                )
            }

            exception.code() == 404 || code == "NOT_FOUND" -> {
                ScanFailure.NotFound(serverMessage ?: "Không tìm thấy bản quét hoặc mặt hàng.")
            }

            exception.code() == 409 && reason == "SCAN_ALREADY_PROCESSING" -> {
                ScanFailure.AlreadyProcessing(
                    serverMessage ?: "Bản quét đang được xử lý trên hệ thống.",
                )
            }

            exception.code() == 409 && reason == "SCAN_ALREADY_CONFIRMED" -> {
                ScanFailure.AlreadyConfirmed(
                    serverMessage ?: "Bản quét này đã được nhập vào tủ lạnh trước đó.",
                )
            }

            exception.code() == 409 || code == "CONFLICT" -> {
                ScanFailure.InvalidStatus(
                    serverMessage ?: "Trạng thái bản quét không hợp lệ cho thao tác này.",
                )
            }

            exception.code() == 429 || code == "RATE_LIMITED" || reason == "SCAN_DAILY_QUOTA_EXCEEDED" -> {
                ScanFailure.QuotaExceeded(
                    serverMessage
                        ?: "Tủ lạnh này đã dùng hết 20 lượt quét hôm nay. Bạn vẫn có thể thêm thực phẩm thủ công.",
                )
            }

            exception.code() == 503 || exception.code() == 504 || code == "SERVICE_UNAVAILABLE" -> {
                ScanFailure.ProviderUnavailable(
                    message =
                        serverMessage
                            ?: "Dịch vụ đọc hóa đơn AI đang bận hoặc quá tải. Vui lòng thử xử lý lại.",
                    isTimeout = reason == "OCR_PROVIDER_TIMEOUT" || exception.code() == 504,
                )
            }

            exception.code() == 400 || code == "VALIDATION_ERROR" -> {
                ScanFailure.Validation(serverMessage ?: "Dữ liệu gửi lên không hợp lệ.")
            }

            else -> {
                ScanFailure.Unknown(serverMessage ?: "Lỗi máy chủ (${exception.code()}).")
            }
        }
    }
}
