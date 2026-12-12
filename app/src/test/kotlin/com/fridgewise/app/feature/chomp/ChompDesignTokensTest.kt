package com.fridgewise.app.feature.chomp

import androidx.compose.ui.graphics.Color
import com.fridgewise.app.feature.auth.ui.AuthColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ChompDesignTokensTest {
    @Test
    fun `light palette aligns with AuthColors emerald brand and pastel splash pill tokens`() {
        val light = ChompColors.Light

        assertEquals(AuthColors.Light.brandGreen, light.brandEmerald)
        assertEquals(AuthColors.Light.brandGreenPressed, light.brandEmeraldDeep)
        assertEquals(Color(0xFF05A946), light.brandEmerald)
        assertEquals(Color(0xFF038C39), light.brandEmeraldDeep)

        assertEquals(Color(0xFFF1FAF3), light.splashBgTop)
        assertEquals(Color(0xFFE5F6EA), light.splashBgBottom)

        assertEquals(Color(0xFF123C29), light.forestInk)
        assertEquals(Color(0xFF191C1A), light.inkDark)
        assertEquals(Color(0xFF3F4945), light.subtitleInk)

        assertEquals(Color(0xFFBEE7FB), light.pill1Bg)
        assertEquals(Color(0xFF123C29), light.pill1Text)
        assertEquals(Color(0xFFE7D4FA), light.pill2Bg)
        assertEquals(Color(0xFF123C29), light.pill2Text)
        assertEquals(Color(0xFFE6F6BD), light.pill3Bg)
        assertEquals(Color(0xFF123C29), light.pill3Text)
        assertEquals(Color(0xFFD5F56C), light.pill4Bg)
        assertEquals(Color(0xFF123C29), light.pill4Text)
    }

    @Test
    fun `light kitchen line art, chef features, and pills maintain high contrast`() {
        val palette = ChompColors.Light
        val inkVsSkin = contrastRatio(palette.chefFeatureInk, palette.chefSkin)
        assertTrue("Light chefFeatureInk vs chefSkin contrast too low: $inkVsSkin", inkVsSkin >= 7.0f)

        val inkVsHighlight = contrastRatio(palette.chefFeatureInk, palette.chefCoatHighlight)
        assertTrue(
            "Light chefFeatureInk vs chefCoatHighlight contrast too low: $inkVsHighlight",
            inkVsHighlight >= 7.0f,
        )

        val sceneVsBowl = contrastRatio(palette.kitchenSceneStroke, palette.kitchenBowlFill)
        assertTrue(
            "Light kitchenSceneStroke vs kitchenBowlFill contrast too low: $sceneVsBowl",
            sceneVsBowl >= 7.0f,
        )

        val sceneVsBowlShade = contrastRatio(palette.kitchenSceneStroke, palette.kitchenBowlShade)
        assertTrue(
            "Light kitchenSceneStroke vs kitchenBowlShade contrast too low: $sceneVsBowlShade",
            sceneVsBowlShade >= 7.0f,
        )

        val sceneVsBgTop = contrastRatio(palette.kitchenSceneStroke, palette.splashBgTop)
        assertTrue(
            "Light kitchenSceneStroke vs splashBgTop contrast too low: $sceneVsBgTop",
            sceneVsBgTop >= 7.0f,
        )

        val sceneVsBgBottom = contrastRatio(palette.kitchenSceneStroke, palette.splashBgBottom)
        assertTrue(
            "Light kitchenSceneStroke vs splashBgBottom contrast too low: $sceneVsBgBottom",
            sceneVsBgBottom >= 7.0f,
        )

        listOf(
            "pill1" to (palette.pill1Text to palette.pill1Bg),
            "pill2" to (palette.pill2Text to palette.pill2Bg),
            "pill3" to (palette.pill3Text to palette.pill3Bg),
            "pill4" to (palette.pill4Text to palette.pill4Bg),
        ).forEach { (pillName, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("Light $pillName text vs bg contrast too low: $ratio", ratio >= 7.0f)
        }
    }

    @Test
    fun `light palette contains zero coral orange or red hues`() {
        val forbiddenRgb =
            setOf(
                0xFF4D2D,
                0xF24D2D,
                0xFF4A4A,
                0xFF8B00,
                0xE53927,
                0xFF8A75,
                0xBD5A12,
                0xFF8A65,
                0xFFD9BE,
            )

        val palette = ChompColors.Light
        paletteTokens(palette).forEach { (tokenName, color) ->
            val rgb =
                (
                    ((color.red * 255f + 0.5f).toInt() shl 16) or
                        ((color.green * 255f + 0.5f).toInt() shl 8) or
                        (color.blue * 255f + 0.5f).toInt()
                )
            assertFalse(
                "Light.$tokenName uses forbidden coral/orange/red color #${rgb.toString(16)}",
                rgb in forbiddenRgb,
            )

            val (hue, saturation) = color.toHueAndSaturation()
            if (saturation > 0.10f) {
                val isWarmRedOrangeCoral = hue in 0f..38f || hue >= 325f
                assertFalse(
                    "Light.$tokenName has coral/orange/red hue ($hue, sat=$saturation)",
                    isWarmRedOrangeCoral,
                )
            }
        }
    }

    @Test
    fun `copy and test tags expose expected FridgeWise splash constants`() {
        assertEquals(listOf("Cook", "smarter", "not", "harder"), ChompCopy.SPLASH_HEADLINE_PILLS)
        assertEquals(
            "Quick & easy recipes from what\u2019s\nalready in your fridge",
            ChompCopy.SPLASH_SUBTITLE,
        )
        assertEquals(1800L, SPLASH_MIN_DISPLAY_MILLIS)

        assertTrue(ChompTestTags.SPLASH_ROOT.isNotBlank())
        assertTrue(ChompTestTags.SPLASH_ARTWORK.isNotBlank())
        assertTrue(ChompTestTags.SPLASH_PILLS_ROW.isNotBlank())
        assertTrue(ChompTestTags.SPLASH_SUBTITLE.isNotBlank())
    }

    private fun contrastRatio(
        first: Color,
        second: Color,
    ): Float {
        val l1 = relativeLuminance(first)
        val l2 = relativeLuminance(second)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun relativeLuminance(color: Color): Float {
        fun linearize(channel: Float): Float =
            if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * linearize(color.red) +
            0.7152f * linearize(color.green) +
            0.0722f * linearize(color.blue)
    }

    private fun Color.toHueAndSaturation(): Pair<Float, Float> {
        val max = maxOf(red, green, blue)
        val min = minOf(red, green, blue)
        val delta = max - min
        val saturation = if (max == 0f) 0f else delta / max
        if (delta == 0f) return 0f to 0f
        val rawHue =
            when (max) {
                red -> 60f * (((green - blue) / delta) % 6f)
                green -> 60f * (((blue - red) / delta) + 2f)
                else -> 60f * (((red - green) / delta) + 4f)
            }
        val hue = if (rawHue < 0f) rawHue + 360f else rawHue
        return hue to saturation
    }

    private fun paletteTokens(p: ChompColorPalette): List<Pair<String, Color>> =
        listOf(
            "splashBgTop" to p.splashBgTop,
            "splashBgBottom" to p.splashBgBottom,
            "brandEmerald" to p.brandEmerald,
            "brandEmeraldDeep" to p.brandEmeraldDeep,
            "brandEmeraldBright" to p.brandEmeraldBright,
            "forestInk" to p.forestInk,
            "inkDark" to p.inkDark,
            "subtitleInk" to p.subtitleInk,
            "pill1Bg" to p.pill1Bg,
            "pill1Text" to p.pill1Text,
            "pill2Bg" to p.pill2Bg,
            "pill2Text" to p.pill2Text,
            "pill3Bg" to p.pill3Bg,
            "pill3Text" to p.pill3Text,
            "pill4Bg" to p.pill4Bg,
            "pill4Text" to p.pill4Text,
            "chefCoatFill" to p.chefCoatFill,
            "chefCoatShade" to p.chefCoatShade,
            "chefCoatHighlight" to p.chefCoatHighlight,
            "chefSkin" to p.chefSkin,
            "chefCheekTint" to p.chefCheekTint,
            "kitchenSceneStroke" to p.kitchenSceneStroke,
            "chefFeatureInk" to p.chefFeatureInk,
            "kitchenAccentStroke" to p.kitchenAccentStroke,
            "kitchenSubtleLine" to p.kitchenSubtleLine,
            "kitchenMittFill" to p.kitchenMittFill,
            "kitchenSpatulaFill" to p.kitchenSpatulaFill,
            "kitchenBowlFill" to p.kitchenBowlFill,
            "kitchenBowlShade" to p.kitchenBowlShade,
            "kitchenProduceFill" to p.kitchenProduceFill,
            "kitchenProduceHighlight" to p.kitchenProduceHighlight,
            "kitchenPitcherLiquid" to p.kitchenPitcherLiquid,
            "kitchenPitcherGlass" to p.kitchenPitcherGlass,
            "kitchenSteamStroke" to p.kitchenSteamStroke,
            "sparkleFill" to p.sparkleFill,
            "herbLeafFill" to p.herbLeafFill,
        )
}
