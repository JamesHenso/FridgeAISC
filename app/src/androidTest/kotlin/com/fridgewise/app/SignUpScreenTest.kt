package com.fridgewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.auth.domain.model.SignUpField
import com.fridgewise.app.feature.auth.signup.EmailConfirmationScreen
import com.fridgewise.app.feature.auth.signup.SignUpScreen
import com.fridgewise.app.feature.auth.signup.SignUpUiState
import com.fridgewise.app.feature.auth.signup.SubmitStatus
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SignUpScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun submitsFullNameEmailPasswordAndHandlesGoogleAndLogInClicks() {
        var submittedName = ""
        var submittedEmail = ""
        var submittedPassword = ""
        var submitClicks = 0
        var googleClicks = 0
        var logInClicks = 0

        composeRule.setContent {
            FridgeWiseTheme {
                var state by remember { mutableStateOf(SignUpUiState()) }
                SignUpScreen(
                    state = state,
                    onNameChange = { state = state.copy(name = it) },
                    onEmailChange = { state = state.copy(email = it) },
                    onPasswordChange = { state = state.copy(password = it) },
                    onAcceptedTermsChange = { state = state.copy(acceptedTerms = it) },
                    onTogglePasswordVisibility = {
                        state = state.copy(isPasswordVisible = !state.isPasswordVisible)
                    },
                    onSubmit = {
                        submitClicks++
                        submittedName = state.name
                        submittedEmail = state.email
                        submittedPassword = state.password
                    },
                    onDismissError = {},
                    onNavigateToSignIn = { logInClicks++ },
                    onSignUpWithGoogle = { googleClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_SUBMIT).performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_NAME).performScrollTo().performTextInput("John Doe")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_EMAIL).performScrollTo().performTextInput("john@example.com")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_PASSWORD).performScrollTo().performTextInput("secret123")

        composeRule.onNodeWithContentDescription("Show password").assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_PASSWORD_TOGGLE).performClick()
        composeRule.onNodeWithContentDescription("Hide password").assertIsDisplayed()

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_TERMS).performScrollTo().performClick()
        composeRule
            .onNodeWithTag(AuthTestTags.SIGN_UP_SUBMIT)
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_GOOGLE).performScrollTo().performClick()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_LOG_IN).performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(1, submitClicks)
            assertEquals("John Doe", submittedName)
            assertEquals("john@example.com", submittedEmail)
            assertEquals("secret123", submittedPassword)
            assertEquals(1, googleClicks)
            assertEquals(1, logInClicks)
        }
    }

    @Test
    fun rendersFieldErrorsAndDismissesBannerError() {
        var dismissed = 0
        composeRule.setContent {
            FridgeWiseTheme {
                SignUpScreen(
                    state =
                        SignUpUiState(
                            fieldErrors =
                                mapOf(
                                    SignUpField.NAME to UiText.Dynamic("Please enter your full name."),
                                    SignUpField.EMAIL to UiText.Dynamic("Please enter a valid email address."),
                                    SignUpField.TERMS to
                                        UiText.Dynamic(
                                            "You must accept the Terms and Privacy Policy.",
                                        ),
                                ),
                            submitStatus = SubmitStatus.Failed(UiText.Dynamic("No internet connection.")),
                        ),
                    onNameChange = {},
                    onEmailChange = {},
                    onPasswordChange = {},
                    onAcceptedTermsChange = {},
                    onTogglePasswordVisibility = {},
                    onSubmit = {},
                    onDismissError = { dismissed++ },
                    onNavigateToSignIn = {},
                )
            }
        }

        composeRule.onNodeWithText("Please enter your full name.").assertIsDisplayed()
        composeRule.onNodeWithText("Please enter a valid email address.").assertIsDisplayed()
        composeRule
            .onNodeWithText("You must accept the Terms and Privacy Policy.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_ERROR_BANNER).assertIsDisplayed()
        composeRule.onNodeWithText("Dismiss").performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(1, dismissed)
        }
    }

    @Test
    fun rendersEmailConfirmationScreen() {
        var backClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                EmailConfirmationScreen(
                    email = "john@example.com",
                    onBackToSignIn = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_CONFIRMATION_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText("Back to Sign In").performClick()

        composeRule.runOnIdle {
            assertEquals(1, backClicks)
        }
    }
}
