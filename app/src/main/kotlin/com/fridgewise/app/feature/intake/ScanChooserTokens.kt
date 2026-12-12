package com.fridgewise.app.feature.intake

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewise.app.ui.theme.Amber10
import com.fridgewise.app.ui.theme.Amber40
import com.fridgewise.app.ui.theme.Amber90
import com.fridgewise.app.ui.theme.ManropeFontFamily

/**
 * Design tokens for the redesigned Scan Mode Chooser Bottom Sheet (`ScanModeChooserSheet`),
 * combining Headspace-style pill selection for target fridges with Revolut-style option rows
 * using FridgeWise's botanical emerald & crisp light palette.
 */
object ScanChooserColors {
    // Modal backdrop & sheet chrome
    val Scrim = Color.Black.copy(alpha = 0.42f)
    val SheetGradientTop = Color(0xFFF3F9F8)
    val SheetGradientBottom = Color(0xFFFFFFFF)
    val DragHandle = QuickEditSheetColors.DragHandle
    val SectionDivider = Color(0xFFE8EFEA)

    // Text hierarchy
    val TitleInk = QuickEditSheetColors.TextPrimary
    val SubtitleInk = QuickEditSheetColors.TextSecondary

    // Fridge selection pills (ViewerOnly / switcher)
    val PillSelectedBg = QuickEditSheetColors.PrimaryCta
    val PillSelectedFg = Color(0xFFFFFFFF)
    val PillUnselectedBg = Color(0xFFFFFFFF)
    val PillUnselectedFg = QuickEditSheetColors.TextPrimary
    val PillUnselectedBorder = Color(0xFFDCE6E4)
    val PillManageBg = Color(0xFFEBF5F3)
    val PillManageFg = QuickEditSheetColors.PrimaryCta
    val PillManageBorder = Color(0xFFCDE2DF)

    // Scan mode cards (Soft Teal primary + selective pastel accents)
    val OptionGroupBorder = Color(0xFFE2ECEA)
    val OptionRowSelectedBg = Color(0xFFEBF5F3)
    val OptionRowSelectedBorder = Color(0xFF53A39B)
    val OptionRowUnselectedBg = Color(0xFFFFFFFF)

    val ReceiptIconCircleBg = Color(0xFFE6F3F1)
    val ReceiptIconCircleSelectedBg = Color(0xFFD0E9E5)
    val ReceiptIconTint = QuickEditSheetColors.PrimaryCta

    val LabelIconCircleBg = Color(0xFFEAF4FB)
    val LabelIconCircleSelectedBg = Color(0xFFD4E9F7)
    val LabelIconTint = Color(0xFF1E6FA3)

    val OptionBadgeBg = QuickEditSheetColors.PrimaryCta
    val OptionBadgeFg = Color(0xFFFFFFFF)
    val OptionBadgeBorder = Color(0xFFFFFFFF)
    val ChevronTint = Color(0xFF8C9994)

    // Blocked / viewer notice states
    val WarningBg = Amber90.copy(alpha = 0.35f)
    val WarningBorder = Amber40.copy(alpha = 0.35f)
    val WarningTitle = Amber10
}

object ScanChooserDimens {
    // Sheet & drag handle
    val SheetTopRadius = 28.dp
    val SheetHorizontalPadding = 20.dp
    val SheetBottomPadding = 24.dp
    val DragHandleTopPadding = 12.dp
    val DragHandleBottomPadding = 10.dp
    val DragHandleWidth = 36.dp
    val DragHandleHeight = 4.dp

    // Vertical rhythm
    val TitleToPillsGap = 18.dp
    val SectionGap = 18.dp

    // Headspace-inspired pill row
    val PillMinHeight = 44.dp
    val PillHorizontalPadding = 16.dp
    val PillVerticalPadding = 10.dp
    val PillHorizontalGap = 10.dp
    val PillVerticalGap = 10.dp
    val PillBorderWidth = 1.dp
    val PillIconSize = 15.dp
    val PillIconGap = 6.dp

    // Scan mode cards
    val OptionGroupCornerRadius = 18.dp
    val OptionRowCornerRadius = 18.dp
    val OptionRowMinHeight = 76.dp
    val OptionRowHorizontalPadding = 16.dp
    val OptionRowVerticalPadding = 15.dp
    val OptionRowGap = 10.dp
    val OptionIconBoxSize = 46.dp
    val OptionIconSize = 22.dp
    val OptionIconToTextGap = 14.dp
    val OptionTitleToDescGap = 3.dp
    val OptionCheckBadgeSize = 16.dp
    val OptionCheckIconSize = 10.dp
    val OptionCheckBadgeBorder = 1.5.dp
    val OptionTrailingChevronSize = 18.dp
}

object ScanChooserShapes {
    val SheetContainer =
        RoundedCornerShape(
            topStart = ScanChooserDimens.SheetTopRadius,
            topEnd = ScanChooserDimens.SheetTopRadius,
        )
    val DragHandle = CircleShape
    val FridgePill = CircleShape
    val OptionGroup = RoundedCornerShape(ScanChooserDimens.OptionGroupCornerRadius)
    val OptionRow = RoundedCornerShape(ScanChooserDimens.OptionRowCornerRadius)
    val OptionIconContainer = CircleShape
}

object ScanChooserTypography {
    val SheetTitle =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.3).sp,
        )

    val PillLabel =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
        )

    val OptionTitle =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 21.sp,
            letterSpacing = 0.sp,
        )

    val OptionDescription =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.1.sp,
        )
}

object ScanChooserMotion {
    const val COLOR_TRANSITION_MILLIS = 150
    const val CONTENT_FADE_MILLIS = 120
    const val SELECTION_FEEDBACK_DELAY_MILLIS = 60L
    const val PILL_PRESS_SCALE = 0.96f
    const val OPTION_ROW_PRESS_SCALE = 0.98f
    const val BADGE_POP_DAMPING = Spring.DampingRatioMediumBouncy
    const val BADGE_POP_STIFFNESS = Spring.StiffnessMediumLow
    val StandardEasing = FastOutSlowInEasing
}
