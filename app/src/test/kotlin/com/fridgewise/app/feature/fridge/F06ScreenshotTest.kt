package com.fridgewise.app.feature.fridge

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class F06ScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private companion object {
        const val OUTPUT_DIR = "f06d"
    }

    private val sampleFridges =
        listOf(
            Fridge("1", "Tủ lạnh của Jonh", FridgeRole.OWNER),
            Fridge("2", "Tủ", FridgeRole.OWNER),
            Fridge("3", "Tủ phòng trọ", FridgeRole.EDITOR),
        )

    private fun outputFile(name: String): String {
        val root =
            generateSequence(File("").absoluteFile) { it.parentFile }
                .first { File(it, "settings.gradle.kts").exists() }
        val dir = File(root, "app/build/outputs/f06-screenshots/$OUTPUT_DIR")
        dir.mkdirs()
        return File(dir, "$name.png").absolutePath
    }

    private fun fridge(state: FridgeManagementUiState) {
        composeRule.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    FridgeManagementScreen(
                        state = state,
                        onBack = {},
                        onRefresh = {},
                        onCreateClick = {},
                        onOpenJoinSheet = {},
                        onSelectFridge = {},
                        onDetailsClick = {},
                        onInviteCodeChange = {},
                        onJoinByCodeSubmit = {},
                        onSheetNameChange = {},
                        onSheetDismiss = {},
                        onSheetSubmit = {},
                    )
                }
            }
        }
    }

    @Test
    fun content_all() {
        fridge(
            FridgeManagementUiState.Content(
                fridges = sampleFridges,
                activeFridgeId = "1",
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("content_all"))
    }

    @Test
    fun content_shared() {
        fridge(
            FridgeManagementUiState.Content(
                fridges = sampleFridges,
                activeFridgeId = "1",
            ),
        )
        composeRule.onNodeWithTag("fwFilterShared").performClick()
        composeRule.onRoot().captureRoboImage(outputFile("content_shared"))
    }

    @Test
    fun empty() {
        fridge(FridgeManagementUiState.Empty())
        composeRule.onRoot().captureRoboImage(outputFile("empty"))
    }

    @Test
    fun loading() {
        fridge(FridgeManagementUiState.Loading)
        composeRule.onRoot().captureRoboImage(outputFile("loading"))
    }

    @Test
    fun error() {
        fridge(FridgeManagementUiState.Error("Mất kết nối. Vui lòng thử lại."))
        composeRule.onRoot().captureRoboImage(outputFile("error"))
    }

    @Test
    fun details_owner_invite_ready() {
        fridge(
            FridgeManagementUiState.Content(
                fridges = sampleFridges,
                activeFridgeId = "1",
                dialog =
                    FridgeDialogState.Details(
                        fridge = sampleFridges[0],
                        invite =
                            InviteState.Ready(
                                code = "K7M2PX9Q",
                                expiresAt = Instant.parse("2026-12-25T00:00:00Z"),
                            ),
                    ),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("details_owner_invite_ready"))
    }

    @Test
    fun details_owner_invite_missing() {
        fridge(
            FridgeManagementUiState.Content(
                fridges = sampleFridges,
                activeFridgeId = "1",
                dialog =
                    FridgeDialogState.Details(
                        fridge = sampleFridges[0],
                        invite = InviteState.Missing,
                    ),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("details_owner_invite_missing"))
    }

    @Test
    fun details_member() {
        fridge(
            FridgeManagementUiState.Content(
                fridges = sampleFridges,
                activeFridgeId = "1",
                dialog =
                    FridgeDialogState.Details(
                        fridge = sampleFridges[2],
                        invite = InviteState.Hidden,
                    ),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("details_member"))
    }
}
