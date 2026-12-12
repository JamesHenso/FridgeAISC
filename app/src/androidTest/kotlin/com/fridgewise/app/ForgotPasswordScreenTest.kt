package com.fridgewise.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.forgot.ForgotPasswordScreen
import com.fridgewise.app.feature.auth.forgot.ForgotPasswordStatus
import com.fridgewise.app.feature.auth.forgot.ForgotPasswordUiState
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ForgotPasswordScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun displaysPrefilledEmailAndHandlesInputSubmitAndBack() {
        var submittedEmail = ""
        var submitClicks = 0
        var backClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                var state by remember { mutableStateOf(ForgotPasswordUiState(email = "tester@example.com")) }
                ForgotPasswordScreen(
                    state = state,
                    onEmailChange = { state = state.copy(email = it) },
                    onSubmit = {
                        submitClicks++
                        submittedEmail = state.email
                    },
                    onBackClick = { backClicks++ },
                )
            }
        }

        composeRule
            .onNodeWithTag(AuthTestTags.FORGOT_EMAIL)
            .assertTextContains("tester@example.com")
        composeRule.captureRecoveryEvidence("01-forgot-password.png")
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_EMAIL).performTextReplacement("new.user@example.com")
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_SUBMIT).performScrollTo().performClick()
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_BACK).performClick()

        composeRule.runOnIdle {
            assertEquals("new.user@example.com", submittedEmail)
            assertEquals(1, submitClicks)
            assertEquals(1, backClicks)
        }
    }

    @Test
    fun displaysFieldAndBannerErrors() {
        composeRule.setContent {
            FridgeWiseTheme {
                ForgotPasswordScreen(
                    state =
                        ForgotPasswordUiState(
                            email = "bad",
                            emailError = UiText.Dynamic("Please enter a valid email address."),
                            errorMessage = UiText.Dynamic("Too many requests."),
                        ),
                    onEmailChange = {},
                    onSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Please enter a valid email address.").assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_ERROR_BANNER).assertIsDisplayed()
        composeRule.onNodeWithText("Too many requests.").assertIsDisplayed()
    }

    @Test
    fun sentSuccessDisplaysCountdownAndAllowsResendAtZero() {
        var resendClicks = 0
        var backClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                ForgotPasswordScreen(
                    state =
                        ForgotPasswordUiState(
                            email = "user@example.com",
                            status = ForgotPasswordStatus.Sent("user@example.com", resendSecondsRemaining = 15),
                        ),
                    onEmailChange = {},
                    onSubmit = {},
                    onResendClick = { resendClicks++ },
                    onBackClick = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.FORGOT_SENT_TITLE).assertIsDisplayed()
        composeRule
            .onNodeWithText("If this email is registered, we will send instructions to reset your password.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("user@example.com", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_RESEND).assertIsNotEnabled()
        composeRule.onNodeWithText("Resend in 15s").assertIsDisplayed()
        composeRule.captureRecoveryEvidence("02-recovery-confirmation.png")
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_BACK_TO_SIGN_IN).performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(0, resendClicks)
            assertEquals(1, backClicks)
        }
    }

    @Test
    fun sentSuccessEnablesResendWhenCountdownReachesZero() {
        var resendClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                ForgotPasswordScreen(
                    state =
                        ForgotPasswordUiState(
                            email = "user@example.com",
                            status = ForgotPasswordStatus.Sent("user@example.com", resendSecondsRemaining = 0),
                        ),
                    onEmailChange = {},
                    onSubmit = {},
                    onResendClick = { resendClicks++ },
                )
            }
        }

        composeRule
            .onNodeWithTag(AuthTestTags.FORGOT_RESEND)
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        composeRule.runOnIdle {
            assertEquals(1, resendClicks)
        }
    }

    @Test
    fun backButtonRemainsPinnedAndClickableWhenBodyIsScrolled() {
        var backClicks = 0
        lateinit var scrollState: androidx.compose.foundation.ScrollState
        lateinit var scope: kotlinx.coroutines.CoroutineScope
        composeRule.setContent {
            FridgeWiseTheme {
                scrollState = rememberScrollState()
                scope = rememberCoroutineScope()
                Box(Modifier.size(384.dp, 500.dp)) {
                    ForgotPasswordScreen(
                        state = ForgotPasswordUiState(email = "user@example.com"),
                        onEmailChange = {},
                        onSubmit = {},
                        onBackClick = { backClicks++ },
                        scrollState = scrollState,
                    )
                }
            }
        }

        composeRule.runOnIdle {
            scope.launch {
                scrollState.scrollTo(scrollState.maxValue)
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertTrue(scrollState.value > 0)
        }
        composeRule.onNodeWithTag(AuthTestTags.FORGOT_BACK).assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(1, backClicks)
        }
    }
}
