package com.fridgewise.app.feature.report

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.fridgewise.app.ui.theme.BrandGreen
import com.fridgewise.app.ui.theme.Ink
import com.fridgewise.app.ui.theme.Red40

@Immutable
data class CategoryChartColor(
    val stroke: Color,
    val container: Color,
)

/**
 * Clean Light-Only SignIn Green & White tokens for the Report & Analytics feature.
 * Built on [BrandGreen], [Ink], and [Red40] with floating white card surfaces.
 */
object ReportUiTokens {
    // Canvas & Floating Card Surfaces
    val CanvasBg = Color(0xFFF5F7F6)
    val CardSurface = Color(0xFFFFFFFF)
    val CardBorder = Color(0xFFEBEFED)
    val CardShadowAmbient = Color(0xFF0F172A).copy(alpha = 0.06f)
    val CardShadowSpot = Color(0xFF0F172A).copy(alpha = 0.08f)
    val SurfaceSubtle = Color(0xFFF6F8F7)

    // Brand & Neutral Text / Tracks
    val PrimaryGreen = BrandGreen
    val PrimaryGreenPressed = Color(0xFF038C39)
    val SoftGreenBg = Color(0xFFE6F6EC)
    val SoftGreenTrack = Color(0xFFEDF7F0)
    val TextPrimary = Ink
    val TextSecondary = Color(0xFF8A8A8E)
    val TextInactiveTab = Color(0xFF5F6B64)
    val DividerHairline = Color(0xFFEDEDED)
    val ProgressTrack = Color(0xFFEFEFEF)

    // Gauge 4-point gradient
    val GaugeTrack = Color(0xFFEEF1F0)
    val GaugeHealthy = BrandGreen
    val GaugeMid = Color(0xFF84CC16)
    val GaugeWarning = Color(0xFFF59E0B)
    val GaugeDanger = Color(0xFFE5484D)

    // Solid Health Status Badges (Gauge card bottom)
    val HealthHealthyBg = BrandGreen
    val HealthHealthyText = Color.White
    val HealthWarningBg = Color(0xFFF59E0B)
    val HealthWarningText = Color.White
    val HealthHighBg = Color(0xFFE5484D)
    val HealthHighText = Color.White

    // Stacked Vertical Pill Bars
    val BarConsumed = BrandGreen
    val BarPurchased = BrandGreen
    val BarWasted = Color(0xFFFF9248)
    val BarWastedAlert = Color(0xFFE5484D)
    val BarTrack = Color(0xFFF2F4F3)

    // Pill Badges
    val PillPositiveBg = Color(0xFFE6F6EC)
    val PillPositiveText = Color(0xFF038C39)
    val PillWarningBg = Color(0xFFFFF4E5)
    val PillWarningText = Color(0xFFB45309)
    val PillDangerBg = Color(0xFFFDECEC)
    val PillDangerText = Red40
    val PillNeutralBg = Color(0xFFF2F4F3)
    val PillNeutralText = Color(0xFF525856)

    // Efficiency Summary Bars
    val ProgressPurchased = Color(0xFF8B5CF6)
    val ProgressConsumed = BrandGreen
    val ProgressWasted = Color(0xFFE5484D)

    // Distinct Light-Mode palette for 7 food categories + "Khác"
    private val CategoryGreen = BrandGreen
    private val CategoryGreenBg = Color(0xFFE6F6EC)
    private val CategoryViolet = Color(0xFF8B5CF6)
    private val CategoryVioletBg = Color(0xFFF1ECFE)
    private val CategoryAmber = Color(0xFFF59E0B)
    private val CategoryAmberBg = Color(0xFFFEF3E2)
    private val CategoryBlue = Color(0xFF3B82F6)
    private val CategoryBlueBg = Color(0xFFE8F1FE)
    private val CategoryCoral = Color(0xFFEF4444)
    private val CategoryCoralBg = Color(0xFFFEEAEA)
    private val CategoryTeal = Color(0xFF14B8A6)
    private val CategoryTealBg = Color(0xFFE5F8F5)
    private val CategoryLime = Color(0xFF84CC16)
    private val CategoryLimeBg = Color(0xFFF1FAE4)
    private val CategorySlate = Color(0xFF8A8A8E)
    private val CategorySlateBg = Color(0xFFF2F4F3)

    val CategoryPalette: List<CategoryChartColor> =
        listOf(
            CategoryChartColor(stroke = CategoryGreen, container = CategoryGreenBg),
            CategoryChartColor(stroke = CategoryViolet, container = CategoryVioletBg),
            CategoryChartColor(stroke = CategoryAmber, container = CategoryAmberBg),
            CategoryChartColor(stroke = CategoryBlue, container = CategoryBlueBg),
            CategoryChartColor(stroke = CategoryCoral, container = CategoryCoralBg),
            CategoryChartColor(stroke = CategoryTeal, container = CategoryTealBg),
            CategoryChartColor(stroke = CategoryLime, container = CategoryLimeBg),
            CategoryChartColor(stroke = CategorySlate, container = CategorySlateBg),
        )

    fun colorForCategory(
        category: String,
        index: Int,
    ): CategoryChartColor {
        if (category.equals("Khác", ignoreCase = true)) {
            return CategoryChartColor(stroke = CategorySlate, container = CategorySlateBg)
        }
        return CategoryPalette[index % (CategoryPalette.size - 1)]
    }
}
