package com.fridgewise.app.feature.chomp

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Reference viewport constants derived from the 390x844 CHOMP design specification. */
object ChompViewport {
    const val REFERENCE_WIDTH = 390f
    const val REFERENCE_HEIGHT = 844f
    const val REFERENCE_ASPECT_RATIO = REFERENCE_WIDTH / REFERENCE_HEIGHT
    const val MIN_SCALE = 0.72f
    const val MAX_SCALE = 1.40f
    const val MIN_FONT_SCALE = 0.85f
    const val MAX_FONT_SCALE = 1.22f
}

/**
 * Responsive viewport metrics derived from the 390x844 CHOMP design reference frame.
 * Scales spacing, shapes, vector canvas proportions, and typography smoothly across
 * compact phones, tall flagship displays (e.g. 1080x2400), and wider viewports.
 */
@Immutable
data class ChompViewportMetrics(
    val widthDp: Float,
    val heightDp: Float,
    val widthScale: Float,
    val heightScale: Float,
    val uniformScale: Float,
    val fontScale: Float,
) {
    /** Scales a reference horizontal distance (in 390-unit reference space) to [Dp]. */
    fun w(referenceUnits: Float): Dp = (referenceUnits * widthScale).dp

    /** Scales a reference vertical distance (in 844-unit reference space) to [Dp]. */
    fun h(referenceUnits: Float): Dp = (referenceUnits * heightScale).dp

    /** Uniformly scales a reference dimension (preserving aspect ratio) to [Dp]. */
    fun u(referenceUnits: Float): Dp = (referenceUnits * uniformScale).dp

    /** Scales a reference font size (in 390x844 design space) to [TextUnit]. */
    fun sp(referenceSp: Float): TextUnit = (referenceSp * fontScale).sp

    companion object {
        const val REFERENCE_WIDTH = ChompViewport.REFERENCE_WIDTH
        const val REFERENCE_HEIGHT = ChompViewport.REFERENCE_HEIGHT
        const val MIN_SCALE = ChompViewport.MIN_SCALE
        const val MAX_SCALE = ChompViewport.MAX_SCALE
        const val MIN_FONT_SCALE = ChompViewport.MIN_FONT_SCALE
        const val MAX_FONT_SCALE = ChompViewport.MAX_FONT_SCALE

        fun from(
            widthDp: Float,
            heightDp: Float,
        ): ChompViewportMetrics {
            val safeWidth = widthDp.coerceAtLeast(1f)
            val safeHeight = heightDp.coerceAtLeast(1f)
            val rawWidthScale = safeWidth / ChompViewport.REFERENCE_WIDTH
            val rawHeightScale = safeHeight / ChompViewport.REFERENCE_HEIGHT
            val widthScale = rawWidthScale.coerceIn(ChompViewport.MIN_SCALE, ChompViewport.MAX_SCALE)
            val heightScale = rawHeightScale.coerceIn(ChompViewport.MIN_SCALE, ChompViewport.MAX_SCALE)
            val uniformScale = minOf(widthScale, heightScale)
            val fontScale = uniformScale.coerceIn(ChompViewport.MIN_FONT_SCALE, ChompViewport.MAX_FONT_SCALE)
            return ChompViewportMetrics(
                widthDp = safeWidth,
                heightDp = safeHeight,
                widthScale = widthScale,
                heightScale = heightScale,
                uniformScale = uniformScale,
                fontScale = fontScale,
            )
        }
    }
}
