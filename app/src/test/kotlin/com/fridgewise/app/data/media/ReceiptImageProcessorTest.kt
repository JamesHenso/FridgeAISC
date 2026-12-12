package com.fridgewise.app.data.media

import androidx.exifinterface.media.ExifInterface
import com.fridgewise.app.data.remote.buildReceiptStoragePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptImageProcessorTest {
    @Test
    fun `computeScaledDimensions keeps tall online screenshots uncropped when width is within limit`() {
        val dims = computeScaledDimensions(srcWidth = 1080, srcHeight = 4800, maxWidth = 1600)
        assertEquals(ImageDimensions(1080, 4800), dims)
    }

    @Test
    fun `computeScaledDimensions downscales width to 1600 while preserving full tall height aspect ratio`() {
        val dims = computeScaledDimensions(srcWidth = 3200, srcHeight = 9600, maxWidth = 1600)
        assertEquals(ImageDimensions(1600, 4800), dims)
    }

    @Test
    fun `computeInSampleSize returns largest power of two keeping decoded width at least maxWidth`() {
        assertEquals(1, computeInSampleSize(srcWidth = 1080, maxWidth = 1600))
        assertEquals(1, computeInSampleSize(srcWidth = 2400, maxWidth = 1600))
        assertEquals(2, computeInSampleSize(srcWidth = 3200, maxWidth = 1600))
        assertEquals(4, computeInSampleSize(srcWidth = 6400, maxWidth = 1600))
    }

    @Test
    fun `exifOrientationToTransform maps rotations and flips accurately`() {
        assertEquals(ExifTransform(90f, false), exifOrientationToTransform(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(ExifTransform(270f, false), exifOrientationToTransform(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(ExifTransform(180f, false), exifOrientationToTransform(ExifInterface.ORIENTATION_ROTATE_180))
        val transpose = exifOrientationToTransform(ExifInterface.ORIENTATION_TRANSPOSE)
        assertEquals(90f, transpose.rotationDegrees, 0.01f)
        assertTrue(transpose.flipHorizontal)
        val normal = exifOrientationToTransform(ExifInterface.ORIENTATION_NORMAL)
        assertEquals(0f, normal.rotationDegrees, 0.01f)
        assertFalse(normal.flipHorizontal)
    }

    @Test
    fun `buildReceiptStoragePath pads two-digit page numbers under fridgeId and scanId`() {
        assertEquals(
            "fridge-1/scan-1/page_01.jpg",
            buildReceiptStoragePath("fridge-1", "scan-1", pageIndex = 0),
        )
        assertEquals(
            "fridge-1/scan-1/page_04.jpg",
            buildReceiptStoragePath("fridge-1", "scan-1", pageIndex = 3),
        )
    }
}
