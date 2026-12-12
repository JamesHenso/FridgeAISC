package com.fridgewise.app.feature.profile

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.edit.EditProfileScreen
import com.fridgewise.app.feature.profile.edit.EditProfileUiState
import com.fridgewise.app.feature.profile.password.ChangePasswordScreen
import com.fridgewise.app.feature.profile.password.ChangePasswordUiState
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class F04ScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private companion object {
        const val OUTPUT_DIR = "v4"
    }

    private val emailProfile =
        UserProfile(
            id = "u-1",
            email = "huy@example.com",
            name = "Đặng Quang Huy",
            avatarUrl = null,
            canChangePassword = true,
        )

    private fun outputFile(name: String): String {
        val root =
            generateSequence(File("").absoluteFile) { it.parentFile }
                .first { File(it, "settings.gradle.kts").exists() }
        val dir = File(root, "app/build/outputs/f04-screenshots/$OUTPUT_DIR")
        dir.mkdirs()
        return File(dir, "$name.png").absolutePath
    }

    private fun account(state: AccountUiState) {
        composeRule.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    AccountScreen(
                        state = state,
                        onBack = {},
                        onEditProfile = {},
                        onChangePassword = {},
                        onManageFridges = {},
                        onSignOutClick = {},
                        onSignOutDismiss = {},
                        onSignOutConfirm = {},
                        onRetry = {},
                        onSignInAgain = {},
                    )
                }
            }
        }
    }

    @Test
    fun edit_profile_load_error_disables_form_and_offers_retry() {
        var retries = 0
        composeRule.setContent {
            FridgeWiseTheme {
                EditProfileScreen(
                    state =
                        EditProfileUiState(
                            isLoading = false,
                            loadError = UiText.Resource(R.string.profile_error_network),
                        ),
                    onBack = {},
                    onNameChange = {},
                    onSave = {},
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithTag("editProfileName").assertIsNotEnabled()
        composeRule.onNodeWithTag("editProfileSave").assertIsNotEnabled()
        composeRule.onNodeWithTag("editProfileRetry").performClick()
        org.junit.Assert.assertEquals(1, retries)
    }

    @Test
    fun account_email() {
        account(
            AccountUiState(
                profile = ProfileSection.Loaded(emailProfile),
                fridgeSummary = FridgeSummary(activeFridgeName = "Tủ nhà", fridgeCount = 3),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("account_email"))
    }

    @Test
    fun account_google() {
        account(
            AccountUiState(
                profile =
                    ProfileSection.Loaded(
                        emailProfile.copy(
                            avatarUrl = "https://example.com/avatar.png",
                            canChangePassword = false,
                        ),
                    ),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("account_google"))
    }

    @Test
    fun account_loading() {
        account(AccountUiState(profile = ProfileSection.Loading))
        composeRule.onRoot().captureRoboImage(outputFile("account_loading"))
    }

    @Test
    fun account_error() {
        account(
            AccountUiState(
                profile =
                    ProfileSection.Error(
                        message = UiText.Resource(R.string.account_error_load),
                        isUnauthorized = false,
                    ),
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("account_error"))
    }

    @Test
    fun account_logout_dialog() {
        account(
            AccountUiState(
                profile = ProfileSection.Loaded(emailProfile),
                fridgeSummary = FridgeSummary(activeFridgeName = "Tủ nhà", fridgeCount = 3),
                isSignOutDialogVisible = true,
            ),
        )
        composeRule.onRoot().captureRoboImage(outputFile("account_logout_dialog"))
    }

    @Test
    fun edit_profile() {
        composeRule.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    EditProfileScreen(
                        state =
                            EditProfileUiState(
                                hasProfile = true,
                                isLoading = false,
                                email = "huy@example.com",
                                originalName = "Đặng Quang Huy",
                                name = "Đặng Quang Huy",
                                isNameValid = true,
                            ),
                        onBack = {},
                        onNameChange = {},
                        onSave = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(outputFile("edit_profile"))
    }

    @Test
    fun edit_profile_error() {
        composeRule.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    EditProfileScreen(
                        state =
                            EditProfileUiState(
                                hasProfile = true,
                                isLoading = false,
                                email = "huy@example.com",
                                name = "   ",
                                nameError = UiText.Resource(R.string.profile_name_required),
                                isNameValid = false,
                            ),
                        onBack = {},
                        onNameChange = {},
                        onSave = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(outputFile("edit_profile_error"))
    }

    @Test
    fun change_password_error() {
        composeRule.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    ChangePasswordScreen(
                        state =
                            ChangePasswordUiState(
                                currentPassword = "wrongpass1",
                                newPassword = "Smoke12345",
                                confirmPassword = "Smoke12345",
                                currentError =
                                    UiText.Resource(
                                        R.string.password_change_wrong_current,
                                    ),
                            ),
                        onBack = {},
                        onCurrentChange = {},
                        onNewChange = {},
                        onConfirmChange = {},
                        onSubmit = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(outputFile("change_password_error"))
    }
}
