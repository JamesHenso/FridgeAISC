package com.fridgewise.app.feature.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** T8: AccountScreen — hides password row for OAuth-only accounts, sign-out dialog confirm. */
class AccountScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val googleOnlyProfile =
        UserProfile(
            id = "user-1",
            email = "test@example.com",
            name = "Đặng Quang Huy",
            avatarUrl = null,
            canChangePassword = false,
        )

    private fun renderAccountScreen(
        state: AccountUiState,
        onSignOutConfirm: () -> Unit = {},
    ) {
        composeRule.setContent {
            FridgeWiseTheme {
                AccountScreen(
                    state = state,
                    onBack = {},
                    onEditProfile = {},
                    onChangePassword = {},
                    onManageFridges = {},
                    onSignOutClick = {},
                    onSignOutDismiss = {},
                    onSignOutConfirm = onSignOutConfirm,
                    onRetry = {},
                    onSignInAgain = {},
                )
            }
        }
    }

    @Test
    fun accountScreen_hidesChangePasswordRow_whenCanChangePasswordFalse() {
        renderAccountScreen(AccountUiState(profile = ProfileSection.Loaded(googleOnlyProfile)))

        composeRule.onNodeWithTag("accountChangePassword").assertDoesNotExist()
        composeRule.onNodeWithTag("accountManageFridges").assertIsDisplayed()
        composeRule.onNodeWithTag("accountSignOut").assertIsDisplayed()
    }

    @Test
    fun signOutDialog_confirmInvokesCallback() {
        var confirmed = 0
        renderAccountScreen(
            state =
                AccountUiState(
                    profile = ProfileSection.Loaded(googleOnlyProfile),
                    isSignOutDialogVisible = true,
                ),
            onSignOutConfirm = { confirmed++ },
        )

        composeRule.onNodeWithTag("accountSignOutConfirm").assertIsDisplayed().performClick()

        assertEquals(1, confirmed)
    }
}
