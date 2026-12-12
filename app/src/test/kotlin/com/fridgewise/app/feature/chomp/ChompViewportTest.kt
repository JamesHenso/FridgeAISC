package com.fridgewise.app.feature.chomp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChompViewportTest {
    @Test
    fun `reference 390x844 viewport yields exact 1x scale factors`() {
        val metrics = ChompViewportMetrics.from(widthDp = 390f, heightDp = 844f)

        assertEquals(1f, metrics.widthScale, 0.0001f)
        assertEquals(1f, metrics.heightScale, 0.0001f)
        assertEquals(1f, metrics.uniformScale, 0.0001f)
        assertEquals(1f, metrics.fontScale, 0.0001f)
        assertEquals(25f, metrics.sp(25f).value, 0.0001f)
        assertEquals(52f, metrics.u(52f).value, 0.0001f)
    }

    @Test
    fun `tall flagship phone 411x914 scales proportionally without exceeding width`() {
        val metrics = ChompViewportMetrics.from(widthDp = 411.4f, heightDp = 914.3f)

        assertTrue(metrics.widthScale > 1f)
        assertTrue(metrics.heightScale > metrics.widthScale)
        assertEquals(metrics.widthScale, metrics.uniformScale, 0.0001f)
        assertTrue(metrics.u(ChompViewportMetrics.REFERENCE_WIDTH).value <= 411.5f)
    }

    @Test
    fun `compact phone 320x568 clamps gracefully to minimum safe scales`() {
        val metrics = ChompViewportMetrics.from(widthDp = 320f, heightDp = 568f)

        assertEquals(ChompViewportMetrics.MIN_SCALE, metrics.heightScale, 0.0001f)
        assertEquals(ChompViewportMetrics.MIN_SCALE, metrics.uniformScale, 0.0001f)
        assertEquals(ChompViewportMetrics.MIN_FONT_SCALE, metrics.fontScale, 0.0001f)
    }

    @Test
    fun `tablet viewport clamps scales to upper bounds`() {
        val metrics = ChompViewportMetrics.from(widthDp = 900f, heightDp = 1280f)

        assertEquals(ChompViewportMetrics.MAX_SCALE, metrics.widthScale, 0.0001f)
        assertEquals(ChompViewportMetrics.MAX_SCALE, metrics.heightScale, 0.0001f)
        assertEquals(ChompViewportMetrics.MAX_SCALE, metrics.uniformScale, 0.0001f)
        assertEquals(ChompViewportMetrics.MAX_FONT_SCALE, metrics.fontScale, 0.0001f)
    }

    @Test
    fun `non-positive viewport dimensions are guarded safely`() {
        val metrics = ChompViewportMetrics.from(widthDp = 0f, heightDp = -10f)

        assertEquals(ChompViewportMetrics.MIN_SCALE, metrics.uniformScale, 0.0001f)
        assertEquals(ChompViewportMetrics.MIN_FONT_SCALE, metrics.fontScale, 0.0001f)
    }
}
