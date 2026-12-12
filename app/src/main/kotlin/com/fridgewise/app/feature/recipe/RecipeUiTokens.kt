package com.fridgewise.app.feature.recipe

import androidx.compose.ui.graphics.Color

/**
 * Light-only color palette for Recipes List and Recipe Detail screens (Modern Editorial 2026),
 * aligned with `docs/references/RECIPES_UI_SPEC.md` §3 and `ChompColors.Light`.
 */
object RecipeUiTokens {
    // Screen 1: Recipes List Canvas Gradient
    val ListBgTop = Color(0xFFE5FA9E)
    val ListBgMid = Color(0xFFDDF4B9)
    val ListBgBottom = Color(0xFFCAE9D1)

    // Screen 1: Category Bar
    val CategoryRingActive = Color(0xFF191C1A)
    val CategoryLabelActive = Color(0xFF191C1A)
    val CategoryLabelInactive = Color(0xFF566A54)

    // Screen 1: Search & Toolbar Controls
    val SearchSurface = Color(0xE8FFFFFF)
    val SearchBorder = Color(0xFFC5E0C0)
    val FilterPillSurface = Color(0xFFF7FCEB)
    val FilterPillBorder = Color(0xFFCFE6C4)
    val FilterActiveBadgeBg = Color(0xFF191C1A)
    val FilterActiveBadgeFg = Color(0xFFFFFFFF)
    val FilterSheetSurface = Color(0xFFFAFDF5)

    // Screen 1: Editorial Recipe Showcase Card
    val CardSurface = Color(0xFFF7FCE4)
    val CardBorder = Color(0xFFE2EECB)
    val MethodTagSurface = Color(0xE6FFFFFF)

    // Screen 1: 4 Pastel Backdrops behind circular dish plates
    val PlateBackdropLavender = Color(0xFFDFC4E6)
    val PlateBackdropPeach = Color(0xFFFDC4B0)
    val PlateBackdropSky = Color(0xFFC2E7FB)
    val PlateBackdropMint = Color(0xFFC4ECD4)
    val PlateBackdrops =
        listOf(
            PlateBackdropLavender,
            PlateBackdropPeach,
            PlateBackdropSky,
            PlateBackdropMint,
        )

    // Screen 1: 3 Pastel Metadata Pills
    val PillServingsBg = Color(0xFFD5F56C)
    val PillTimeBg = Color(0xFFE5C9EC)
    val PillDifficultyBg = Color(0xFFF9B88B)

    // Screen 2: Recipe Detail Canvas Gradient
    val DetailBgTop = Color(0xFFFCE2FD)
    val DetailBgMid = Color(0xFFF8ECFF)
    val DetailBgBottom = Color(0xFFFDF6FE)
    val DetailCardSurface = Color(0xB8FFFFFF)
    val DetailTableBorder = Color(0xFF191C1A)
    val DetailTableFill = Color(0x4DFFFFFF)
    val DetailServingCardBg = Color(0xFFEAF9E1)
    val DetailServingCardBorder = Color(0xFFBDE4B9)

    // Common Inks & Brand Accents
    val InkPrimary = Color(0xFF191C1A)
    val InkSecondary = Color(0xFF3F4945)
    val InkMuted = Color(0xFF5C6661)
    val BrandEmerald = Color(0xFF05A946)
    val DeepPine = Color(0xFF12664F)
    val ForestInk = Color(0xFF123C29)
    val FavoriteRed = Color(0xFFE11D48)
    val SkeletonLight = Color(0x99FFFFFF)
}
