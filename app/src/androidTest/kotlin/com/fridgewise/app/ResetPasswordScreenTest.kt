package com.fridgewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.reset.ResetPasswordScreen
import com.fridgewise.app.feature.auth.reset.ResetPasswordStatus
import com.fridgewise.app.feature.auth.reset.ResetPasswordUiState
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ResetPasswordScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun acceptsNewPasswordConfirmationAndHandlesSubmitAndBack() {
        var submittedPassword = ""
        var submittedConfirm = ""
        var submitClicks = 0
        var backClicks = 0

        composeRule.setContent {
            FridgeWiseTheme {
                var state by remember { mutableStateOf(ResetPasswordUiState()) }
                ResetPasswordScreen(
                    email = "chef@fridgewise.app",
                    state = state,
                    onPasswordChange = { state = state.copy(password = it) },
                    onConfirmPasswordChange = { state = state.copy(confirmPassword = it) },
                    onTogglePasswordVisibility = {
                        state = state.copy(isPasswordVisible = !state.isPasswordVisible)
                    },
                    onToggleConfirmPasswordVisibility = {
                        state = state.copy(isConfirmPasswordVisible = !state.isConfirmPasswordVisible)
                    },
                    onSubmit = {
                        submitClicks++
                        submittedPassword = state.password
                        submittedConfirm = state.confirmPassword
                    },
                    onContinueClick = {},
                    onBackClick = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Enter a new password for chef@fridgewise.app.").assertIsDisplayed()
        composeRule.captureRecoveryEvidence("03-reset-password.png")
        composeRule.onNodeWithTag(AuthTestTags.RESET_PASSWORD).performScrollTo().performTextInput("newSecret123")
        composeRule
            .onNodeWithTag(AuthTestTags.RESET_CONFIRM_PASSWORD)
            .performScrollTo()
            .performTextInput("newSecret123")
        composeRule.onNodeWithTag(AuthTestTags.RESET_SUBMIT).performScrollTo().performClick()
        composeRule.onNodeWithTag(AuthTestTags.RESET_BACK).performClick()

        composeRule.runOnIdle {
            assertEquals("newSecret123", submittedPassword)
            assertEquals("newSecret123", submittedConfirm)
            assertEquals(1, submitClicks)
            assertEquals(1, backClicks)
        }
    }

    @Test
    fun rendersValidationAndBannerErrors() {
        composeRule.setContent {
            FridgeWiseTheme {
                ResetPasswordScreen(
                    email = "chef@fridgewise.app",
                    state =
                        ResetPasswordUiState(
                            passwordError = UiText.Dynamic("Password must be at least 8 characters."),
                            confirmPasswordError = UiText.Dynamic("Passwords do not match."),
                            errorMessage = UiText.Dynamic("Your reset session has expired."),
                        ),
                    onPasswordChange = {},
                    onConfirmPasswordChange = {},
                    onTogglePasswordVisibility = {},
                    onToggleConfirmPasswordVisibility = {},
                    onSubmit = {},
                    onContinueClick = {},
                    onBackClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Password must be at least 8 characters.").assertIsDisplayed()
        composeRule.onNodeWithText("Passwords do not match.").assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.RESET_ERROR_BANNER).assertIsDisplayed()
    }

    @Test
    fun rendersSuccessStateAndInvokesContinue() {
        var continueClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                ResetPasswordScreen(
                    email = "chef@fridgewise.app",
                    state = ResetPasswordUiState(status = ResetPasswordStatus.Success),
                    onPasswordChange = {},
                    onConfirmPasswordChange = {},
                    onTogglePasswordVisibility = {},
                    onToggleConfirmPasswordVisibility = {},
                    onSubmit = {},
                    onContinueClick = { continueClicks++ },
                    onBackClick = {},
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.RESET_SUCCESS_TITLE).assertIsDisplayed()
        composeRule.captureRecoveryEvidence("04-password-updated.png")
        composeRule.onNodeWithTag(AuthTestTags.RESET_CONTINUE).performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(1, continueClicks)
        }
    }
}
