package com.fridgewise.app.feature.profile.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily

/** Palette for the Account hub (`feature/profile`). */
object ProfileUiTokens {
    val Canvas = Color(0xFFF7F8F7)
    val Card = Color(0xFFFFFFFF)
    val CardBorder = Color(0xFFEEF1EF)
    val FieldBorder = Color(0xFFE3E7E4)
    val FieldBg = Color(0xFFF1F3F2)
    val Divider = Color(0xFFF0F2F1)
    val Ink = Color(0xFF16201B)
    val Sub = Color(0xFF8A938E)
    val Faint = Color(0xFFC2C8C4)
    val AvatarPlaceholder = Color(0xFFE6E9E7)

    val Accent = FridgeUiTokens.Emerald
    val Danger = FridgeUiTokens.ErrorFg
}

/** Single type scale for feature/profile — no ad-hoc sizes elsewhere. */
object ProfileTypography {
    val Title =
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            color = ProfileUiTokens.Ink,
        )
    val Subtitle =
        TextStyle(
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = ProfileUiTokens.Sub,
        )
    val RowTitle =
        TextStyle(
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            color = ProfileUiTokens.Ink,
        )
    val RowDesc = Subtitle
    val FieldText =
        TextStyle(
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            color = ProfileUiTokens.Ink,
        )
    val FieldLabel =
        TextStyle(
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = ProfileUiTokens.Ink,
        )
    val SectionHeader =
        TextStyle(
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = ProfileUiTokens.Ink,
        )
    val HeroTitle =
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            color = ProfileUiTokens.Ink,
        )
    val StatsValue =
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            color = ProfileUiTokens.Ink,
        )
    val Button =
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = Color.White,
        )
    val Error =
        TextStyle(
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            color = ProfileUiTokens.Danger,
        )
}
