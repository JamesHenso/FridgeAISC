package com.fridgewise.app.feature.intake

import androidx.compose.ui.graphics.Color
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.ui.theme.Cream
import com.fridgewise.app.ui.theme.Green10
import com.fridgewise.app.ui.theme.Green80

/**
 * Light-only palette tokens for OCR Intake (`feature/intake`), unifying `Color.kt` and
 * `FridgeUiTokens` plus alpha-layered camera overlay colors.
 */
object ScanUiTokens {
    // Camera overlay (DESIGN_SYSTEM.md §4: Color.Black / Color.White with alpha)
    val CameraScrim = Color.Black.copy(alpha = 0.56f)
    val CameraControlBg = Color.White.copy(alpha = 0.16f)
    val CameraPillBg = Color.Black.copy(alpha = 0.60f)
    val CameraHintBorder = Color.White.copy(alpha = 0.28f)
    val ViewfinderAccent = Green80
    val ViewfinderAccentText = Green10
    val LaserGlow = Green80.copy(alpha = 0.35f)
    val LaserCore = Green80

    // Light Processing & Bridge & Put-Away surfaces
    val CanvasTop = FridgeUiTokens.CanvasTop
    val CanvasMid = FridgeUiTokens.CanvasMid
    val CanvasBottom = Cream
    val Emerald = FridgeUiTokens.Emerald
    val MintSurface = FridgeUiTokens.MintSurface
    val MintBorder = FridgeUiTokens.MintBorder
}
