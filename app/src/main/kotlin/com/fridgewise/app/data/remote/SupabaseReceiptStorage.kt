package com.fridgewise.app.data.remote

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanFailureException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

const val RECEIPT_STORAGE_BUCKET = "receipts"

fun buildReceiptStoragePath(
    fridgeId: String,
    scanId: String,
    pageIndex: Int,
    fileExtension: String = "jpg",
): String {
    require(fridgeId.isNotBlank() && scanId.isNotBlank()) { "fridgeId and scanId must not be blank" }
    require(pageIndex >= 0) { "pageIndex must be >= 0" }
    val pageNumber = (pageIndex + 1).toString().padStart(2, '0')
    val cleanExt = fileExtension.trim().trimStart('.').ifBlank { "jpg" }
    return "$fridgeId/$scanId/page_$pageNumber.$cleanExt"
}

interface ReceiptStorageUploader {
    suspend fun uploadReceiptImage(
        storagePath: String,
        bytes: ByteArray,
        contentType: String = "image/jpeg",
    )
}

@Singleton
class SupabaseReceiptStorage
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
    ) : ReceiptStorageUploader {
        override suspend fun uploadReceiptImage(
            storagePath: String,
            bytes: ByteArray,
            contentType: String,
        ) {
            try {
                val client = clientProvider.get()
                client.storage.from(RECEIPT_STORAGE_BUCKET).upload(
                    path = storagePath,
                    data = bytes,
                ) {
                    upsert = true
                    this.contentType = ContentType.parse(contentType)
                }
            } catch (e: ScanFailureException) {
                throw e
            } catch (e: RestException) {
                val message = e.description ?: e.message ?: ""
                val lower = message.lowercase()
                val failure =
                    when {
                        e.statusCode == 401 || lower.contains("jwt") || lower.contains("unauthorized") -> {
                            ScanFailure.Unauthorized("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
                        }

                        e.statusCode == 403 || lower.contains("forbidden") || lower.contains("policy") -> {
                            ScanFailure.Forbidden(
                                "Bạn không có quyền tải ảnh lên tủ lạnh này.",
                            )
                        }

                        else -> {
                            ScanFailure.StorageUploadFailed(
                                "Không thể tải ảnh lên máy chủ lưu trữ. Vui lòng thử lại.",
                            )
                        }
                    }
                throw ScanFailureException(failure, e)
            } catch (e: IOException) {
                throw ScanFailureException(
                    ScanFailure.Network("Mất kết nối mạng khi tải ảnh lên. Vui lòng kiểm tra kết nối."),
                    e,
                )
            } catch (e: Exception) {
                throw ScanFailureException(
                    ScanFailure.StorageUploadFailed("Tải ảnh thất bại. Vui lòng thử lại."),
                    e,
                )
            }
        }
    }
