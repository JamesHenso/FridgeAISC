package com.fridgewise.app.feature.intake

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.ui.theme.FridgeWiseTheme

class DebugScannerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var state by remember {
                mutableStateOf(
                    ScanFlowUiState(
                        fridgeId = "debug-fridge",
                        fridgeName = "Tủ bếp chính",
                        sourceType = ScanSourceType.RECEIPT,
                        capturedUris =
                            listOf(
                                "android.resource://$packageName/drawable/cat_recipe_pork",
                            ),
                    ),
                )
            }

            FridgeWiseTheme {
                ScannerScreen(
                    state = state,
                    hasCameraPermission = true,
                    cameraReady = true,
                    onClose = { finish() },
                    onSwitchMode = {},
                    onToggleTorch = { state = state.copy(torchEnabled = !state.torchEnabled) },
                    onOpenGallery = {},
                    onOpenSettings = {},
                    onCapture = {},
                    onRemovePage = { uri ->
                        state = state.copy(capturedUris = state.capturedUris.filterNot { it == uri })
                    },
                    onContinueReceipt = {},
                    cameraPreview = {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF15201A), Color(0xFF233229)),
                                        ),
                                    ),
                        )
                    },
                )
            }
        }
    }
}
