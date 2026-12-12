package com.fridgewise.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val LightColors =
    lightColorScheme(
        primary = Green40,
        onPrimary = Cream,
        primaryContainer = Green90,
        onPrimaryContainer = Green10,
        secondary = Sage40,
        onSecondary = Cream,
        secondaryContainer = Sage90,
        onSecondaryContainer = Sage10,
        tertiary = Amber40,
        onTertiary = Cream,
        tertiaryContainer = Amber90,
        onTertiaryContainer = Amber10,
        error = Red40,
        onError = Cream,
        errorContainer = Red90,
        onErrorContainer = Red10,
        background = Cream,
        onBackground = Ink,
        surface = Cream,
        onSurface = Ink,
        surfaceVariant = CreamHighest,
        onSurfaceVariant = InkSurfaceVariant,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = CreamLow,
        surfaceContainer = CreamContainer,
        surfaceContainerHigh = CreamHigh,
        surfaceContainerHighest = CreamHighest,
        surfaceBright = Cream,
        surfaceDim = CreamDim,
        outline = InkOutline,
        outlineVariant = InkOutlineVariant,
        inverseSurface = InkInverseSurface,
        inverseOnSurface = InkInverseOnSurface,
        inversePrimary = Green80,
        surfaceTint = Green40,
    )

@Composable
fun FridgeWiseTheme(
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(LocalContext.current)
        } else {
            LightColors
        }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FridgeWiseShapes,
        content = content,
    )
}
