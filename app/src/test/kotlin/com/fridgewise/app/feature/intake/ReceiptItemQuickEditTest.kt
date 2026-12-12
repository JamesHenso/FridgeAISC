package com.fridgewise.app.feature.intake

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptItemQuickEditTest {
    private val transformation = ThousandSeparatorVisualTransformation()

    @Test
    fun `formats empty and short numeric strings without separators`() {
        assertEquals("", transformation.filter(AnnotatedString("")).text.text)
        assertEquals("5", transformation.filter(AnnotatedString("5")).text.text)
        assertEquals("60", transformation.filter(AnnotatedString("60")).text.text)
        assertEquals("601", transformation.filter(AnnotatedString("601")).text.text)
    }

    @Test
    fun `formats thousands and millions with Vietnamese dot separators`() {
        assertEquals("6.018", transformation.filter(AnnotatedString("6018")).text.text)
        assertEquals("60.185", transformation.filter(AnnotatedString("60185")).text.text)
        assertEquals("1.250.000", transformation.filter(AnnotatedString("1250000")).text.text)
    }

    @Test
    fun `offset mapping stays monotonic and within valid bounds for all offsets`() {
        listOf("", "5", "601", "6018", "60185", "1250000").forEach { raw ->
            val result = transformation.filter(AnnotatedString(raw))
            val formatted = result.text.text
            val mapping = result.offsetMapping

            var prevTransformed = -1
            for (orig in 0..raw.length) {
                val mapped = mapping.originalToTransformed(orig)
                assertTrue("originalToTransformed($orig)=$mapped out of bounds", mapped in 0..formatted.length)
                assertTrue("originalToTransformed not monotonic at $orig", mapped >= prevTransformed)
                prevTransformed = mapped
            }

            var prevOriginal = -1
            for (trans in 0..formatted.length) {
                val mapped = mapping.transformedToOriginal(trans)
                assertTrue("transformedToOriginal($trans)=$mapped out of bounds", mapped in 0..raw.length)
                assertTrue("transformedToOriginal not monotonic at $trans", mapped >= prevOriginal)
                prevOriginal = mapped
            }
        }
    }
}
