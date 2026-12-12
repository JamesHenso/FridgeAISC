package com.fridgewise.app.feature.chomp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Android platform helper that keeps system status & navigation bar icon contrast
 * legible on fixed-brand full-bleed or scrolled surfaces without clobbering incoming
 * routes during NavHost exit transitions.
 */
@Composable
fun ChompSystemBarsEffect(
    lightStatusBars: Boolean,
    lightNavigationBars: Boolean,
    enforceNavContrast: Boolean = false,
) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentLightStatus by rememberUpdatedState(lightStatusBars)
    val currentLightNav by rememberUpdatedState(lightNavigationBars)
    val currentEnforceNav by rememberUpdatedState(enforceNavContrast)

    fun applySystemBars() {
        val window = view.context.findActivity()?.window ?: return
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = currentLightStatus
        controller.isAppearanceLightNavigationBars = currentLightNav
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = currentEnforceNav
        }
    }

    LaunchedEffect(view, lightStatusBars, lightNavigationBars, enforceNavContrast) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            applySystemBars()
        }
    }

    DisposableEffect(lifecycleOwner, view) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    applySystemBars()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
