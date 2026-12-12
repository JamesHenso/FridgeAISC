package com.fridgewise.app.feature.fridge

import androidx.compose.ui.graphics.Color

/**
 * Light-only botanical emerald palette for Fridge Management (`feature/fridge`)
 * and the TopBar fridge switcher pill in `MainScaffold`.
 */
object FridgeUiTokens {
    // Atmospheric Canvas & TopBar
    val CanvasTop = Color(0xFFEAF6EE)
    val CanvasMid = Color(0xFFF4FAF6)
    val CanvasBottom = Color(0xFFFAFBF9)
    val CanvasAmbientGlow = Color(0xFFC9EED7)
    val TopBarScrolledBg = Color(0xF5F6FBF7)

    // Botanical Emerald & Layered Gradient Stops
    val HeroGradStart = Color(0xFF085233)
    val HeroGradMid = Color(0xFF0C7B47)
    val HeroGradEnd = Color(0xFF18A35D)
    val HeroHighlightGlow = Color(0xFFB4F8CF)
    val HeroVignette = Color(0xFF053320)
    val HeroShadow = Color(0xFF0A663C)
    val LivePulseDot = Color(0xFF86EFAC)

    // Brand Emerald & Mint Surfaces (also referenced by MainScaffold)
    val Emerald = Color(0xFF0E8F4E)
    val EmeraldDeep = Color(0xFF0A6E3D)
    val EmeraldBorder = Color(0xFF169E5A)
    val MintSurface = Color(0xFFE7F6EC)
    val MintSurfaceTop = Color(0xFFECF9F1)
    val MintSurfaceBottom = Color(0xFFDDF2E5)
    val MintBorder = Color(0xFFBFE4CC)
    val SkeletonMint = Color(0xFFD2ECDC)
    val MintTileBg = Color(0xFFF3FAF5)
    val ActiveCardStart = Color(0xFFEDF9F2)
    val ActiveCardEnd = Color(0xFFF6FCF8)
    val SegmentTrack = Color(0xFFE5F0E9)
    val SegmentTrackBorder = Color(0xFFD7E7DD)
    val ForestInk = Color(0xFF0E3A26)
    val DeepPine = Color(0xFF126347)

    // Elevated Surfaces & Inks
    val InkPrimary = Color(0xFF122119)
    val InkSecondary = Color(0xFF3E5247)
    val InkMuted = Color(0xFF5D7266)
    val CardSurface = Color(0xFFFFFFFF)
    val CardOutline = Color(0xFFE0EBE4)
    val CardShadow = Color(0xFF0F3D27)
    val SheetSurface = Color(0xFFFCFEFC)
    val DragHandle = Color(0xFFC6DACA)
    val InputFill = Color(0xFFF4F9F5)

    // Subtle Role Accents
    val RoleOwnerBg = Color(0xFFE5F6EB)
    val RoleOwnerFg = Color(0xFF0F6B3E)
    val RoleEditorBg = Color(0xFFF1EBFC)
    val RoleEditorFg = Color(0xFF563791)
    val RoleViewerBg = Color(0xFFE8F3FA)
    val RoleViewerFg = Color(0xFF1C5A80)

    // Accents & States
    val SnowflakeBgTop = Color(0xFFE8F5FD)
    val SnowflakeBgBottom = Color(0xFFD8EEFC)
    val SnowflakeTint = Color(0xFF0284C7)
    val ErrorBg = Color(0xFFFFE4E2)
    val ErrorFg = Color(0xFFB91C1C)
}
