package com.fridgewise.app.feature.recipe

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * Spring bounce press scale animation evaluated in the Draw phase via [graphicsLayer]
 * so interactive buttons, chips, and recipe cards respond at 60/120fps without relayouts.
 */
@Composable
fun Modifier.pressScaleAnimation(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.94f,
): Modifier {
    val isInspection = LocalInspectionMode.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !isInspection) pressedScale else 1f,
        animationSpec =
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        label = "PressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
