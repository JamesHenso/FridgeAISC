package com.fridgewise.app

import androidx.annotation.StringRes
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
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.feature.auth.domain.model.SignUpError
import com.fridgewise.app.feature.auth.domain.model.SignUpException
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import com.fridgewise.app.feature.auth.domain.usecase.SignUpUseCase
import com.fridgewise.app.feature.auth.domain.usecase.ValidateSignUpFormUseCase
import com.fridgewise.app.feature.auth.signup.SignUpRoute
import com.fridgewise.app.feature.auth.signup.SignUpViewModel
import com.fridgewise.app.feature.auth.ui.AuthTestTags
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * FW-F02-C integration tests: real SignUpRoute + SignUpViewModel + use cases, with Supabase replaced by an
 * in-memory repository so runs never create users on the shared project. Complements [SignUpScreenTest],
 * which only renders the stateless screen. Case IDs refer to docs/contracts/F02_SIGN_UP.md §3.2.
 *
 * Expected texts are read from string resources so the tests follow whatever language the app ships.
 */
class SignUpFlowTest {
    @get:Rule val composeRule = createComposeRule()

    private class RecordingAuthRepository(
        private val result: () -> SignUpOutcome,
    ) : AuthRepository {
        val requests = mutableListOf<SignUpRequest>()
        var ensureActiveFridgeCalls = 0

        override val sessionState: Flow<AuthSessionState> = flowOf(AuthSessionState.SignedOut)

        override suspend fun signIn(
            email: String,
            password: String,
        ) = Unit

        override suspend fun signInWithGoogle() = Unit

        override suspend fun signUp(request: SignUpRequest): SignUpOutcome {
            requests += request
            return result()
        }

        override suspend fun sendPasswordResetEmail(email: String) = Unit

        override suspend fun updatePassword(newPassword: String) = Unit

        override suspend fun ensureActiveFridge() {
            ensureActiveFridgeCalls++
        }

        override suspend fun signOut() = Unit
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var signedUp = false
    private var backToSignIn = false

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ): String = context.getString(id, *args)

    private fun launch(repository: RecordingAuthRepository) {
        val viewModel = SignUpViewModel(ValidateSignUpFormUseCase(), SignUpUseCase(repository))
        composeRule.setContent {
            FridgeWiseTheme {
                SignUpRoute(
                    onSignedUp = { signedUp = true },
                    onNavigateToSignIn = { backToSignIn = true },
                    viewModel = viewModel,
                )
            }
        }
    }

    private fun fillValidForm(email: String = " Nam.Test@Example.com ") {
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_NAME).performTextInput("Nguyễn Hoàng Nam")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_EMAIL).performTextInput(email)
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_PASSWORD).performTextInput("matkhau123")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_TERMS).performScrollTo().performClick()
    }

    private fun submit() {
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_SUBMIT).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun happyPath_confirmEmailEnabled_showsCheckEmailScreenWithDefaultFridgeName() {
        val repository = RecordingAuthRepository { SignUpOutcome.ConfirmationRequired("nam.test@example.com") }
        launch(repository)

        fillValidForm()
        submit()

        composeRule.onNodeWithText(text(R.string.auth_signup_confirmation_title)).assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_CONFIRMATION_MESSAGE).assertIsDisplayed()
        // The redesigned form has no fridge-name field: the first fridge is named after the user.
        assertEquals(
            listOf(
                SignUpRequest(
                    name = "Nguyễn Hoàng Nam",
                    fridgeName = "Tủ lạnh của Nguyễn Hoàng Nam",
                    email = "nam.test@example.com",
                    password = "matkhau123",
                ),
            ),
            repository.requests,
        )
        assertEquals(0, repository.ensureActiveFridgeCalls)

        composeRule.onNodeWithText(text(R.string.auth_back_to_sign_in)).performClick()
        assertTrue(backToSignIn)
    }

    @Test
    fun happyPath_sessionReturned_ensuresFridgeAndLeavesScreen() {
        val repository = RecordingAuthRepository { SignUpOutcome.SignedIn }
        launch(repository)

        fillValidForm()
        submit()

        composeRule.waitUntil(timeoutMillis = 5_000) { signedUp }
        assertEquals(1, repository.ensureActiveFridgeCalls)
    }

    @Test
    fun negative_invalidForm_showsFieldErrorsWithoutCallingSupabase() {
        val repository = RecordingAuthRepository { SignUpOutcome.SignedIn }
        launch(repository)

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_EMAIL).performTextInput("nam@")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_PASSWORD).performTextInput("1234567")
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_TERMS).performScrollTo().performClick()
        submit()

        composeRule.onNodeWithText(text(R.string.auth_signup_name_required)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.auth_signup_invalid_email)).assertIsDisplayed()
        composeRule
            .onNodeWithText(text(R.string.auth_signup_password_too_short, 8))
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(repository.requests.isEmpty())
    }

    @Test
    fun negative_e1_emailAlreadyRegistered_showsEmailFieldError() {
        launch(RecordingAuthRepository { throw SignUpException(SignUpError.EmailAlreadyRegistered) })

        fillValidForm()
        submit()

        composeRule
            .onNodeWithText(text(R.string.auth_signup_email_registered))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_SUBMIT).assertIsEnabled()
    }

    @Test
    fun negative_e7_offline_showsRetryMessageAndKeepsInput() {
        launch(RecordingAuthRepository { throw SignUpException(SignUpError.Network) })

        fillValidForm()
        submit()

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_ERROR_BANNER).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.auth_signup_network_error)).assertIsDisplayed()
        composeRule.onNodeWithText("Nguyễn Hoàng Nam").assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.auth_dismiss)).performClick()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_ERROR_BANNER).assertDoesNotExist()
    }

    @Test
    fun negative_e8_rateLimited_showsWaitMessage() {
        launch(RecordingAuthRepository { throw SignUpException(SignUpError.RateLimited) })

        fillValidForm()
        submit()

        composeRule
            .onNodeWithText(text(R.string.auth_signup_rate_limited))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun edge_e6_submitDisabledUntilTermsAccepted() {
        val repository = RecordingAuthRepository { SignUpOutcome.SignedIn }
        launch(repository)

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_SUBMIT).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_TERMS).performScrollTo().performClick()
        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_SUBMIT).assertIsEnabled()
        assertTrue(repository.requests.isEmpty())
    }

    @Test
    fun edge_passwordVisibilityToggle() {
        launch(RecordingAuthRepository { SignUpOutcome.SignedIn })

        composeRule.onNodeWithTag(AuthTestTags.SIGN_UP_PASSWORD).performTextInput("matkhau123")

        composeRule.onNodeWithContentDescription(text(R.string.auth_password_show)).performClick()
        composeRule.onNodeWithContentDescription(text(R.string.auth_password_hide)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(text(R.string.auth_password_hide)).performClick()
        composeRule.onNodeWithContentDescription(text(R.string.auth_password_show)).assertIsDisplayed()
    }
}
