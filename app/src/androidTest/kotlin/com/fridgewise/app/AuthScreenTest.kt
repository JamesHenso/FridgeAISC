package com.fridgewise.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.AuthScreen
import com.fridgewise.app.feature.auth.AuthUiState
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun submitsEmailAndPassword() {
        var submittedEmail: String? = null
        var submittedPassword: String? = null
        composeRule.setContent {
            FridgeWiseTheme {
                AuthScreen(
                    state = AuthUiState.SignedOut(),
                    onSignIn = { email, password ->
                        submittedEmail = email
                        submittedPassword = password
                    },
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_EMAIL).performTextInput("user@example.com")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_PASSWORD).performTextInput("123456")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_SUBMIT).performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals("user@example.com", submittedEmail)
            assertEquals("123456", submittedPassword)
        }
    }

    @Test
    fun invokesForgotPasswordGoogleAndCreateAccountActions() {
        var forgotEmail: String? = null
        var googleClicks = 0
        var createAccountClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                AuthScreen(
                    state = AuthUiState.SignedOut(),
                    onSignIn = { _, _ -> },
                    onNavigateToForgotPassword = { forgotEmail = it },
                    onSignInWithGoogle = { googleClicks++ },
                    onNavigateToSignUp = { createAccountClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_EMAIL).performTextInput("imshuvo97@gmail.com")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_FORGOT_PASSWORD).performScrollTo().performClick()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_GOOGLE).performScrollTo().performClick()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_CREATE_ACCOUNT).performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals("imshuvo97@gmail.com", forgotEmail)
            assertEquals(1, googleClicks)
            assertEquals(1, createAccountClicks)
        }
    }

    @Test
    fun togglesPasswordVisibility() {
        composeRule.setContent {
            FridgeWiseTheme {
                AuthScreen(
                    state = AuthUiState.SignedOut(),
                    onSignIn = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Show password").assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_PASSWORD_TOGGLE).performClick()
        composeRule.onNodeWithContentDescription("Hide password").assertIsDisplayed()
    }

    @Test
    fun rendersFieldAndBannerErrorsAndClearsOnEdit() {
        composeRule.setContent {
            FridgeWiseTheme {
                var state by remember {
                    mutableStateOf(
                        AuthUiState.SignedOut(
                            errorMessage = UiText.Dynamic("Invalid credentials."),
                            emailError = null,
                        ),
                    )
                }
                AuthScreen(
                    state = state,
                    onSignIn = { _, _ ->
                        state =
                            AuthUiState.SignedOut(
                                errorMessage = UiText.Dynamic("Please enter a valid email address."),
                                emailError = UiText.Dynamic("Please enter a valid email address."),
                            )
                    },
                    onClearFieldError = { clearEmail, _ ->
                        if (clearEmail) {
                            state = state.copy(emailError = null, errorMessage = null)
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_ERROR_BANNER).assertIsDisplayed()
        composeRule.onNodeWithText("Invalid credentials.").assertIsDisplayed()

        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_SUBMIT).performScrollTo().performClick()
        composeRule.onNodeWithText("Please enter a valid email address.").assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_EMAIL).assertIsEnabled().performTextInput("a")
        composeRule.onNodeWithText("Please enter a valid email address.").assertDoesNotExist()
    }

    @Test
    fun reportsWaveCoverageFalseWhenScrolledPastRightEdgeAndKeepsPasswordInteractive() {
        var latestWaveCoversStatusBar = true
        var statusBarHeightPx = 0
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        composeRule.setContent {
            FridgeWiseTheme {
                scrollState = rememberScrollState()
                scope = rememberCoroutineScope()
                statusBarHeightPx = WindowInsets.statusBars.getTop(LocalDensity.current)
                Box(Modifier.size(384.dp, 500.dp)) {
                    AuthScreen(
                        state = AuthUiState.SignedOut(),
                        onSignIn = { _, _ -> },
                        onWaveCoversStatusBarChange = { latestWaveCoversStatusBar = it },
                        scrollState = scrollState,
                    )
                }
            }
        }

        composeRule.runOnIdle {
            assertTrue(latestWaveCoversStatusBar)
            scope.launch {
                scrollState.scrollTo(scrollState.maxValue)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(AuthTestTags.SIGN_IN_PASSWORD).performScrollTo().performTextInput("secret123")
        composeRule.runOnIdle {
            if (statusBarHeightPx > 0) {
                assertFalse(latestWaveCoversStatusBar)
            }
        }
    }
}
