package com.fridgewise.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.AuthUiState
import com.fridgewise.app.feature.auth.ui.AuthColorPalette
import com.fridgewise.app.feature.auth.ui.AuthColors
import com.fridgewise.app.feature.chomp.ChompColorPalette
import com.fridgewise.app.feature.chomp.ChompColors
import com.fridgewise.app.feature.chomp.ChompCopy
import com.fridgewise.app.feature.chomp.ChompSplashScreen
import com.fridgewise.app.feature.chomp.ChompTestTags
import com.fridgewise.app.navigation.FridgeWiseRootHost
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import com.fridgewise.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** UI instrumentation tests verifying the FridgeWise auto-splash screen, responsiveness, and root transitions. */
class ChompScreensTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun splashScreen_displaysFourPillsAndSubtitle_withoutBadgeOrBottomNav() {
        composeRule.setContent {
            FridgeWiseTheme {
                ChompSplashScreen()
            }
        }

        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertIsDisplayed()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ARTWORK).assertIsDisplayed()
        ChompCopy.SPLASH_HEADLINE_PILLS.forEach { word ->
            composeRule.onNodeWithText(word).assertIsDisplayed()
        }
        composeRule.onNodeWithText(ChompCopy.SPLASH_SUBTITLE).assertIsDisplayed()

        // Obsolete Screen 1 chrome removed cleanly
        composeRule.onNodeWithText("FridgeWise").assertDoesNotExist()
        composeRule.onNodeWithText("Next").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Onboarding step 1 of 2").assertDoesNotExist()
    }

    @Test
    fun splashScreen_narrow320dpAndLargeFontScale_rendersWithoutClipping() {
        composeRule.setContent {
            FridgeWiseTheme {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
                ) {
                    Box(modifier = Modifier.size(width = 320.dp, height = 640.dp)) {
                        ChompSplashScreen()
                    }
                }
            }
        }

        ChompCopy.SPLASH_HEADLINE_PILLS.forEach { word ->
            val bounds = composeRule.onNodeWithText(word).assertIsDisplayed().getBoundsInRoot()
            assertTrue("Pill '$word' clipped left edge: $bounds", bounds.left >= 0.dp)
            assertTrue("Pill '$word' clipped right edge: $bounds", bounds.right <= 320.dp)
        }
        composeRule.onNodeWithText(ChompCopy.SPLASH_SUBTITLE).assertIsDisplayed()
    }

    @Test
    fun splashScreen_compactLandscapeHeight_remainsScrollableAndUsable() {
        composeRule.setContent {
            FridgeWiseTheme {
                Box(modifier = Modifier.size(width = 480.dp, height = 320.dp)) {
                    ChompSplashScreen()
                }
            }
        }

        ChompCopy.SPLASH_HEADLINE_PILLS.forEach { word ->
            composeRule.onNodeWithText(word).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText(ChompCopy.SPLASH_SUBTITLE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun splashScreen_systemNightMode_stillUsesLightPaletteAndRendersContent() {
        var resolvedChompPalette: ChompColorPalette? = null
        var resolvedAuthPalette: AuthColorPalette? = null
        var resolvedPrimary: Color? = null
        var resolvedBackground: Color? = null
        var resolvedSurface: Color? = null
        var resolvedOnSurface: Color? = null
        var resolvedError: Color? = null

        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.DarkMode(true)) {
                FridgeWiseTheme {
                    resolvedChompPalette = ChompColors.current
                    resolvedAuthPalette = AuthColors.current
                    val scheme = MaterialTheme.colorScheme
                    resolvedPrimary = scheme.primary
                    resolvedBackground = scheme.background
                    resolvedSurface = scheme.surface
                    resolvedOnSurface = scheme.onSurface
                    resolvedError = scheme.error
                    ChompSplashScreen()
                }
            }
        }

        composeRule.runOnIdle {
            assertEquals(ChompColors.Light, resolvedChompPalette)
            assertEquals(AuthColors.Light, resolvedAuthPalette)
            assertEquals(LightColors.primary, resolvedPrimary)
            assertEquals(LightColors.background, resolvedBackground)
            assertEquals(LightColors.surface, resolvedSurface)
            assertEquals(LightColors.onSurface, resolvedOnSurface)
            assertEquals(LightColors.error, resolvedError)
        }
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ARTWORK).assertIsDisplayed()
        ChompCopy.SPLASH_HEADLINE_PILLS.forEach { word ->
            composeRule.onNodeWithText(word).assertIsDisplayed()
        }
        composeRule.onNodeWithText(ChompCopy.SPLASH_SUBTITLE).assertIsDisplayed()
    }

    @Test
    fun rootHost_holdsSplashWhileLoading_thenAdvancesToAuthWhenSignedOut_andNeverReplaysSplash() {
        var authState by mutableStateOf<AuthUiState>(AuthUiState.Loading)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeWiseRootHost(
                    authState = authState,
                    splash = { isSessionReady, onSplashComplete ->
                        ChompSplashScreen(
                            isSessionReady = isSessionReady,
                            minDisplayMillis = 300L,
                            onSplashComplete = onSplashComplete,
                        )
                    },
                    authGraph = { Text("Auth SignIn") },
                    mainGraph = { session -> Text("Main Workspace ${session.email}") },
                    unavailableScreen = { Text("Unavailable") },
                )
            }
        }

        // Advance well past 300ms while session is still Loading -> Splash must stay visible
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertIsDisplayed()
        composeRule.onNodeWithText("Auth SignIn").assertDoesNotExist()

        // Session resolves to SignedOut -> Splash auto-advances smoothly to Auth
        authState = AuthUiState.SignedOut()
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Auth SignIn").assertIsDisplayed()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertDoesNotExist()

        // Sign in -> transitions to Main; Sign out -> back to Auth without replaying Splash
        authState = AuthUiState.Authenticated(sessionId = "s1", email = "chef@fridgewise.app")
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Main Workspace chef@fridgewise.app").assertIsDisplayed()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertDoesNotExist()

        authState = AuthUiState.SignedOut()
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Auth SignIn").assertIsDisplayed()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertDoesNotExist()
    }

    @Test
    fun rootHost_advancesDirectlyToMain_whenAuthenticatedAfterMinSplashDelay() {
        var authState by mutableStateOf<AuthUiState>(
            AuthUiState.Authenticated(sessionId = "s1", email = "ready@fridgewise.app"),
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeWiseRootHost(
                    authState = authState,
                    splash = { isSessionReady, onSplashComplete ->
                        ChompSplashScreen(
                            isSessionReady = isSessionReady,
                            minDisplayMillis = 400L,
                            onSplashComplete = onSplashComplete,
                        )
                    },
                    authGraph = { Text("Auth SignIn") },
                    mainGraph = { session -> Text("Main Workspace ${session.email}") },
                    unavailableScreen = { state ->
                        val msg = (state.message as? UiText.Dynamic)?.value.orEmpty()
                        Text("Unavailable $msg")
                    },
                )
            }
        }

        // Before 400ms elapsed, Splash must remain displayed
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertIsDisplayed()

        // After 400ms + exit transition, advances straight to Main without flashing Auth
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Main Workspace ready@fridgewise.app").assertIsDisplayed()
        composeRule.onNodeWithText("Auth SignIn").assertDoesNotExist()
        composeRule.onNodeWithTag(ChompTestTags.SPLASH_ROOT).assertDoesNotExist()

        // Sanity check Unavailable transition after splash finished
        authState = AuthUiState.Unavailable(UiText.Dynamic("Offline"))
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Unavailable Offline").assertIsDisplayed()
        composeRule.onNodeWithText("Auth SignIn").assertDoesNotExist()
    }

    @Test
    fun rootHost_routesPasswordRecoveryBeforeMainWorkspace() {
        var authState by mutableStateOf<AuthUiState>(
            AuthUiState.PasswordRecovery(sessionId = "s1", email = "recover@fridgewise.app"),
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeWiseRootHost(
                    authState = authState,
                    splash = { isSessionReady, onSplashComplete ->
                        ChompSplashScreen(
                            isSessionReady = isSessionReady,
                            minDisplayMillis = 300L,
                            onSplashComplete = onSplashComplete,
                        )
                    },
                    authGraph = { Text("Auth SignIn") },
                    mainGraph = { session -> Text("Main Workspace ${session.email}") },
                    unavailableScreen = { Text("Unavailable") },
                    passwordRecoveryScreen = { recovery -> Text("Reset Password ${recovery.email}") },
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reset Password recover@fridgewise.app").assertIsDisplayed()
        composeRule.onNodeWithText("Main Workspace recover@fridgewise.app").assertDoesNotExist()

        authState = AuthUiState.Authenticated(sessionId = "s1", email = "recover@fridgewise.app")
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Main Workspace recover@fridgewise.app").assertIsDisplayed()
    }
}
