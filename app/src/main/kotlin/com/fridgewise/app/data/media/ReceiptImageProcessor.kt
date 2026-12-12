package com.fridgewise.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.fridgewise.app.domain.model.ProcessedImagePayload
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanFailureException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class ImageDimensions(
    val width: Int,
    val height: Int,
)

data class ExifTransform(
    val rotationDegrees: Float,
    val flipHorizontal: Boolean,
)

/**
 * Scales width down to at most [maxWidth] while preserving aspect ratio and never cropping height,
 * so tall online order screenshots remain intact end-to-end.
 */
fun computeScaledDimensions(
    srcWidth: Int,
    srcHeight: Int,
    maxWidth: Int = MAX_RECEIPT_IMAGE_WIDTH,
): ImageDimensions {
    require(srcWidth > 0 && srcHeight > 0) { "Kích thước ảnh không hợp lệ." }
    require(maxWidth > 0) { "Chiều rộng tối đa phải lớn hơn 0." }
    if (srcWidth <= maxWidth) {
        return ImageDimensions(width = srcWidth, height = srcHeight)
    }
    val ratio = maxWidth.toDouble() / srcWidth.toDouble()
    val scaledHeight = (srcHeight.toDouble() * ratio).roundToInt().coerceAtLeast(1)
    return ImageDimensions(width = maxWidth, height = scaledHeight)
}

/**
 * Computes the largest power-of-2 [BitmapFactory.Options.inSampleSize] whose decoded width
 * remains at least [maxWidth].
 */
fun computeInSampleSize(
    srcWidth: Int,
    maxWidth: Int = MAX_RECEIPT_IMAGE_WIDTH,
): Int {
    if (srcWidth <= 0 || maxWidth <= 0) return 1
    var sampleSize = 1
    while (srcWidth / (sampleSize * 2) >= maxWidth) {
        sampleSize *= 2
    }
    return sampleSize
}

fun exifOrientationToTransform(orientation: Int): ExifTransform =
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(0f, flipHorizontal = true)
        ExifInterface.ORIENTATION_ROTATE_180 -> ExifTransform(180f, flipHorizontal = false)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> ExifTransform(180f, flipHorizontal = true)
        ExifInterface.ORIENTATION_TRANSPOSE -> ExifTransform(90f, flipHorizontal = true)
        ExifInterface.ORIENTATION_ROTATE_90 -> ExifTransform(90f, flipHorizontal = false)
        ExifInterface.ORIENTATION_TRANSVERSE -> ExifTransform(270f, flipHorizontal = true)
        ExifInterface.ORIENTATION_ROTATE_270 -> ExifTransform(270f, flipHorizontal = false)
        else -> ExifTransform(0f, flipHorizontal = false)
    }

const val MAX_RECEIPT_IMAGE_WIDTH = 1600
const val MAX_RECEIPT_IMAGE_BYTES = 3_500_000

interface ReceiptImageProcessor {
    suspend fun process(uriString: String): ProcessedImagePayload
}

@Singleton
class AndroidReceiptImageProcessor
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : ReceiptImageProcessor {
        override suspend fun process(uriString: String): ProcessedImagePayload =
            withContext(Dispatchers.IO) {
                val uri = Uri.parse(uriString)
                val orientation =
                    openInputStream(uri)?.use { stream ->
                        runCatching {
                            ExifInterface(stream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL,
                            )
                        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    } ?: ExifInterface.ORIENTATION_NORMAL

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val boundsStream =
                    openInputStream(uri)
                        ?: throw ScanFailureException(
                            ScanFailure.Validation("Không thể đọc tệp ảnh đã chọn."),
                        )
                boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }

                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    throw ScanFailureException(
                        ScanFailure.Validation("Định dạng ảnh không hợp lệ. Vui lòng chọn ảnh JPEG hoặc PNG."),
                    )
                }

                val transform = exifOrientationToTransform(orientation)
                val orientedRawWidth =
                    if (transform.rotationDegrees == 90f || transform.rotationDegrees == 270f) {
                        bounds.outHeight
                    } else {
                        bounds.outWidth
                    }

                val decodeOptions =
                    BitmapFactory.Options().apply {
                        inSampleSize = computeInSampleSize(orientedRawWidth, MAX_RECEIPT_IMAGE_WIDTH)
                    }

                var decoded: Bitmap? = null
                var oriented: Bitmap? = null
                var finalBitmap: Bitmap? = null
                try {
                    decoded =
                        openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOptions) }
                            ?: throw ScanFailureException(
                                ScanFailure.Validation("Không thể giải mã ảnh. Vui lòng thử ảnh khác."),
                            )

                    oriented = applyExifTransform(decoded, transform)
                    val targetDims =
                        computeScaledDimensions(
                            srcWidth = oriented.width,
                            srcHeight = oriented.height,
                            maxWidth = MAX_RECEIPT_IMAGE_WIDTH,
                        )
                    finalBitmap =
                        if (targetDims.width < oriented.width || targetDims.height < oriented.height) {
                            Bitmap.createScaledBitmap(oriented, targetDims.width, targetDims.height, true)
                        } else {
                            oriented
                        }

                    val compressedBytes = compressToSafeJpeg(finalBitmap)
                    ProcessedImagePayload(
                        bytes = compressedBytes,
                        mimeType = "image/jpeg",
                        fileExtension = "jpg",
                    )
                } finally {
                    if (finalBitmap != null && finalBitmap !== oriented) {
                        finalBitmap.recycle()
                    }
                    if (oriented != null && oriented !== decoded) {
                        oriented.recycle()
                    }
                    decoded?.recycle()
                }
            }

        private fun openInputStream(uri: Uri): InputStream? {
            if (uri.scheme == "file") {
                val path = uri.path
                if (!path.isNullOrBlank()) {
                    val file = File(path)
                    if (file.isFile) {
                        return file.inputStream()
                    }
                }
            }
            return context.contentResolver.openInputStream(uri)
        }

        private fun applyExifTransform(
            source: Bitmap,
            transform: ExifTransform,
        ): Bitmap {
            if (transform.rotationDegrees == 0f && !transform.flipHorizontal) {
                return source
            }
            val matrix = Matrix()
            if (transform.flipHorizontal) {
                matrix.postScale(-1f, 1f)
            }
            if (transform.rotationDegrees != 0f) {
                matrix.postRotate(transform.rotationDegrees)
            }
            return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }

        private fun compressToSafeJpeg(bitmap: Bitmap): ByteArray {
            val qualities = intArrayOf(88, 78, 68, 58, 48)
            var latestBytes = ByteArray(0)
            for (quality in qualities) {
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                latestBytes = stream.toByteArray()
                if (latestBytes.size <= MAX_RECEIPT_IMAGE_BYTES) {
                    return latestBytes
                }
            }
            return latestBytes
        }
    }
