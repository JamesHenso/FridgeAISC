package com.fridgewise.app.feature.chomp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

const val SPLASH_MIN_DISPLAY_MILLIS = 1800L

/**
 * Centralized Emerald & Mint color tokens for FridgeWise's auto-splash screen.
 * Synced with `AuthColors` (`#05A946`, `#038C39`, `#191C1A`) and completely free of
 * orange, red, or coral tones.
 */
@Immutable
data class ChompColorPalette(
    // Splash screen gradient & inks
    val splashBgTop: Color,
    val splashBgBottom: Color,
    val brandEmerald: Color,
    val brandEmeraldDeep: Color,
    val brandEmeraldBright: Color,
    val forestInk: Color,
    val inkDark: Color,
    val subtitleInk: Color,
    // Splash 4-chip pastel headline pills ("Cook", "smarter", "not", "harder")
    val pill1Bg: Color,
    val pill1Text: Color,
    val pill2Bg: Color,
    val pill2Text: Color,
    val pill3Bg: Color,
    val pill3Text: Color,
    val pill4Bg: Color,
    val pill4Text: Color,
    // Kitchen & Chef line-art illustration tokens
    val chefCoatFill: Color,
    val chefCoatShade: Color,
    val chefCoatHighlight: Color,
    val chefSkin: Color,
    val chefCheekTint: Color,
    val kitchenSceneStroke: Color,
    val chefFeatureInk: Color,
    val kitchenAccentStroke: Color,
    val kitchenSubtleLine: Color,
    val kitchenMittFill: Color,
    val kitchenSpatulaFill: Color,
    val kitchenBowlFill: Color,
    val kitchenBowlShade: Color,
    val kitchenProduceFill: Color,
    val kitchenProduceHighlight: Color,
    val kitchenPitcherLiquid: Color,
    val kitchenPitcherGlass: Color,
    val kitchenSteamStroke: Color,
    val sparkleFill: Color,
    val herbLeafFill: Color,
)

object ChompColors {
    val Light =
        ChompColorPalette(
            splashBgTop = Color(0xFFF1FAF3),
            splashBgBottom = Color(0xFFE5F6EA),
            brandEmerald = Color(0xFF05A946),
            brandEmeraldDeep = Color(0xFF038C39),
            brandEmeraldBright = Color(0xFF05A946),
            forestInk = Color(0xFF123C29),
            inkDark = Color(0xFF191C1A),
            subtitleInk = Color(0xFF3F4945),
            pill1Bg = Color(0xFFBEE7FB),
            pill1Text = Color(0xFF123C29),
            pill2Bg = Color(0xFFE7D4FA),
            pill2Text = Color(0xFF123C29),
            pill3Bg = Color(0xFFE6F6BD),
            pill3Text = Color(0xFF123C29),
            pill4Bg = Color(0xFFD5F56C),
            pill4Text = Color(0xFF123C29),
            chefCoatFill = Color(0xFF05A946),
            chefCoatShade = Color(0xFF038C39),
            chefCoatHighlight = Color(0xFFFFFFFF),
            chefSkin = Color(0xFFFFFBF4),
            chefCheekTint = Color(0xFFF5E9CC),
            kitchenSceneStroke = Color(0xFF191C1A),
            chefFeatureInk = Color(0xFF191C1A),
            kitchenAccentStroke = Color(0xFF2D8A56),
            kitchenSubtleLine = Color(0xFFB4D6C2),
            kitchenMittFill = Color(0xFFA7E3BE),
            kitchenSpatulaFill = Color(0xFF7ED9A4),
            kitchenBowlFill = Color(0xFFFFFFFF),
            kitchenBowlShade = Color(0xFFDDF0E4),
            kitchenProduceFill = Color(0xFF16A34A),
            kitchenProduceHighlight = Color(0xFFA7F3D0),
            kitchenPitcherLiquid = Color(0xFF34D399),
            kitchenPitcherGlass = Color(0xFFFFFFFF).copy(alpha = 0.80f),
            kitchenSteamStroke = Color(0xFF2D8A56).copy(alpha = 0.72f),
            sparkleFill = Color(0xFF05A946),
            herbLeafFill = Color(0xFF15803D),
        )

    val current: ChompColorPalette
        @Composable
        @ReadOnlyComposable
        get() = Light
}

/** Shared copy constants for the FridgeWise auto-splash screen. */
object ChompCopy {
    val SPLASH_HEADLINE_PILLS = listOf("Cook", "smarter", "not", "harder")
    const val SPLASH_SUBTITLE = "Quick & easy recipes from what\u2019s\nalready in your fridge"
    const val CD_CHEF_ILLUSTRATION = "FridgeWise kitchen chef illustration"
}

/** Stable semantics test tags used by UI instrumentation tests and UI dump verification. */
object ChompTestTags {
    const val SPLASH_ROOT = "chomp_splash_root"
    const val SPLASH_ARTWORK = "chomp_splash_artwork"
    const val SPLASH_PILLS_ROW = "chomp_splash_pills_row"
    const val SPLASH_SUBTITLE = "chomp_splash_subtitle"
}
