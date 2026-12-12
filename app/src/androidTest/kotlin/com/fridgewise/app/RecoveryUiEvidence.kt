package com.fridgewise.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

internal fun ComposeTestRule.captureRecoveryEvidence(fileName: String) {
    if (InstrumentationRegistry.getArguments().getString("captureRecoveryEvidence") != "true") return

    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val directory = File(context.filesDir, "f03-ui-evidence").apply { mkdirs() }
    val bitmap = onRoot().captureToImage().asAndroidBitmap()
    File(directory, fileName).outputStream().use { stream ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
    }
}
