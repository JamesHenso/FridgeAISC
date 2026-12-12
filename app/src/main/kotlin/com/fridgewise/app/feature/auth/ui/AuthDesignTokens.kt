package com.fridgewise.app.feature.auth.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewise.app.ui.theme.BrandGreen
import com.fridgewise.app.ui.theme.Red40

@Immutable
data class AuthColorPalette(
    val brandGreen: Color,
    val brandGreenContainer: Color,
    val brandGreenPressed: Color,
    val surface: Color,
    val googleButtonBg: Color,
    val googleButtonPressed: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val underlineInactive: Color,
    val eyeIconTint: Color,
    val errorRed: Color,
    val onBrandGreen: Color,
    val successBadgeBg: Color,
)

object AuthColors {
    val Light =
        AuthColorPalette(
            brandGreen = BrandGreen,
            brandGreenContainer = BrandGreen,
            brandGreenPressed = Color(0xFF038C39),
            surface = Color(0xFFFFFFFF),
            googleButtonBg = Color(0xFFF2F2F2),
            googleButtonPressed = Color(0xFFE6E6E6),
            textPrimary = Color(0xFF191C1A),
            textSecondary = Color(0xFF8A8A8E),
            underlineInactive = Color(0xFFE5E5E5),
            eyeIconTint = Color(0xFFA0A0A5),
            errorRed = Red40,
            onBrandGreen = Color(0xFFFFFFFF),
            successBadgeBg = Color(0xFFE6F6EC),
        )

    val current: AuthColorPalette
        @Composable
        @ReadOnlyComposable
        get() = Light
}

object AuthShapes {
    val button = RoundedCornerShape(12.dp)
    val banner = RoundedCornerShape(12.dp)
}

object AuthMetrics {
    val horizontalPadding = 28.dp
    val buttonHeight = 52.dp
    val fieldSpacing = 18.dp
    val buttonSpacing = 14.dp
    val googleIconSize = 20.dp
    val googleIconGap = 10.dp
    val minTouchTarget = 48.dp

    val titleFontSize = 25.sp
    val subtitleFontSize = 13.sp
    val subtitleLineHeight = 18.sp
    val fieldLabelFontSize = 12.sp
    val fieldTextFontSize = 15.sp
    val errorFontSize = 12.sp
    val primaryButtonFontSize = 15.sp
    val googleButtonFontSize = 14.sp
    val linkFontSize = 13.sp

    val signInWaveHeaderHeight = 228.dp
    val signInImeWaveExtraHeight = 68.dp
    val forgotWaveHeaderHeight = 384.dp
    val forgotImeWaveExtraHeight = 76.dp
    val forgotIllustrationHeight = 256.dp
    val signUpVegetablesMaxHeight = 225.dp
    val textFieldBringIntoViewClearance = 84.dp
    val authButtonBringIntoViewClearance = 108.dp
}
