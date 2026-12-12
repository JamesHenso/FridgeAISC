package com.fridgewise.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.fridge.FridgeDialogState
import com.fridgewise.app.feature.fridge.FridgeManagementScreen
import com.fridgewise.app.feature.fridge.FridgeManagementUiState
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FridgeManagementScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsCleanHierarchyWithoutRedundantAiSlopTextOrReloadButton() {
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges =
                                listOf(
                                    Fridge("1", "Tủ chủ nhà", FridgeRole.OWNER),
                                    Fridge("2", "Tủ chia sẻ", FridgeRole.EDITOR),
                                ),
                            activeFridgeId = "1",
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Quản lý tủ").assertIsDisplayed()
        composeRule.onNodeWithTag("fwActiveHeroCard").assertIsDisplayed()
        composeRule.onAllNodesWithText("Tủ chủ nhà").onLast().assertIsDisplayed()
        composeRule.onNodeWithText("Tủ chia sẻ").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Chi tiết Tủ chủ nhà").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Chi tiết Tủ chia sẻ").assertIsDisplayed()

        // Redundant labels and manual reload button are removed
        composeRule.onNodeWithText("2 tủ khả dụng").assertDoesNotExist()
        composeRule.onNodeWithText("ĐANG HOẠT ĐỘNG").assertDoesNotExist()
        composeRule.onNodeWithText("Đang sử dụng").assertDoesNotExist()
        composeRule.onNodeWithText("Chạm để đổi tủ").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Tải lại").assertDoesNotExist()
    }

    @Test
    fun showsReadOnlyNoteWhenEditorOpensDetailsSheet() {
        val shared = Fridge("2", "Tủ chia sẻ", FridgeRole.EDITOR)
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges = listOf(shared),
                            activeFridgeId = "2",
                            dialog = FridgeDialogState.Details(fridge = shared),
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Chi tiết tủ lạnh").assertIsDisplayed()
        composeRule.onNodeWithText("Chỉ chủ tủ mới có quyền đổi tên tủ lạnh này.").assertIsDisplayed()
        composeRule.onNodeWithText("Lưu thay đổi").assertDoesNotExist()
    }

    @Test
    fun showsEmptyStateCreateAndJoinButtons() {
        var joinClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state = FridgeManagementUiState.Empty(),
                    onRefresh = {},
                    onCreateClick = {},
                    onOpenJoinSheet = { joinClicks++ },
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Bạn chưa có tủ lạnh nào").assertIsDisplayed()
        composeRule.onNodeWithText("Tạo tủ lạnh đầu tiên").assertIsDisplayed()
        composeRule.onNodeWithText("Tham gia bằng mã mời").assertIsDisplayed().performClick()
        assertEquals(1, joinClicks)
    }

    @Test
    fun segmentedTabsFilterCardsAndShowInviteCodeCardInSharedTab() {
        var enteredCode by mutableStateOf("")
        var joinSubmits = 0
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges =
                                listOf(
                                    Fridge("1", "Tủ bếp chính", FridgeRole.OWNER),
                                    Fridge("2", "Tủ chia sẻ", FridgeRole.EDITOR),
                                    Fridge("3", "Tủ nhà ngoại", FridgeRole.VIEWER),
                                ),
                            activeFridgeId = "1",
                            inviteCodeInput = enteredCode,
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onInviteCodeChange = { enteredCode = it.uppercase() },
                    onJoinByCodeSubmit = { joinSubmits++ },
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithTag("fwFilterMine").performClick()
        composeRule.onAllNodesWithText("Tủ bếp chính").onLast().assertIsDisplayed()
        composeRule.onNodeWithText("Tủ chia sẻ").assertDoesNotExist()
        composeRule.onNodeWithTag("fwCreateFridgeAction").assertIsDisplayed()

        composeRule.onNodeWithTag("fwFilterShared").performClick()
        composeRule.onNodeWithTag("fwJoinInviteCard").assertIsDisplayed()
        composeRule.onNodeWithTag("fwCreateFridgeAction").assertDoesNotExist()
        composeRule.onNodeWithText("Tủ chia sẻ").assertIsDisplayed()
        composeRule.onNodeWithText("Tủ nhà ngoại").assertIsDisplayed()

        composeRule.onNodeWithTag("fwInviteCodeInput").performTextInput("ABCD2345")
        composeRule.onNodeWithTag("fwJoinByCodeButton").performClick()
        assertEquals("ABCD2345", enteredCode)
        assertEquals(1, joinSubmits)
    }

    @Test
    fun quickPresetChipsInCreateSheetUpdateNameInput() {
        var latestName = ""
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges = listOf(Fridge("1", "Tủ bếp chính", FridgeRole.OWNER)),
                            activeFridgeId = "1",
                            dialog = FridgeDialogState.Create(),
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = { latestName = it },
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Gợi ý nhanh").assertIsDisplayed()
        composeRule.onNodeWithText("Tủ phòng trọ").performClick()
        assertEquals("Tủ phòng trọ", latestName)
    }

    @Test
    fun createActionRowInvokesCreateClick() {
        var createClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges = listOf(Fridge("1", "Tủ bếp chính", FridgeRole.OWNER)),
                            activeFridgeId = "1",
                        ),
                    onRefresh = {},
                    onCreateClick = { createClicks++ },
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Tạo tủ mới").assertIsDisplayed().performClick()
        assertEquals(1, createClicks)
    }

    @Test
    fun selectingInactiveCardInvokesSelectFridge() {
        var selectedId: String? = null
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges =
                                listOf(
                                    Fridge("1", "Tủ chủ nhà", FridgeRole.OWNER),
                                    Fridge("2", "Tủ chia sẻ", FridgeRole.EDITOR),
                                ),
                            activeFridgeId = "1",
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = { selectedId = it },
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Tủ chia sẻ").performClick()
        assertEquals("2", selectedId)
    }

    @Test
    fun showsLoadingSkeletonState() {
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state = FridgeManagementUiState.Loading,
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithTag("fwFridgeLoading").assertIsDisplayed()
    }

    @Test
    fun showsErrorStateWithRetryCallback() {
        var retryClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state = FridgeManagementUiState.Error("Mất kết nối"),
                    onRefresh = {},
                    onRetry = { retryClicks++ },
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Không thể tải danh sách tủ").assertIsDisplayed()
        composeRule.onNodeWithText("Mất kết nối").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    fun createSheetShowsCounterErrorAndPinnedCtaAtLargeFontScale() {
        var activeDialog by mutableStateOf<FridgeDialogState>(FridgeDialogState.Create())
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
            ) {
                FridgeWiseTheme {
                    FridgeManagementScreen(
                        state =
                            FridgeManagementUiState.Content(
                                fridges = listOf(Fridge("1", "Tủ bếp chính", FridgeRole.OWNER)),
                                activeFridgeId = "1",
                                dialog = activeDialog,
                            ),
                        onRefresh = {},
                        onCreateClick = {},
                        onSelectFridge = {},
                        onDetailsClick = {},
                        onSheetNameChange = {},
                        onSheetDismiss = {},
                        onSheetSubmit = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Tạo tủ lạnh mới").assertIsDisplayed()
        composeRule.onNodeWithText("0/100").assertIsDisplayed()
        composeRule.onNodeWithText("Tạo tủ lạnh").assertIsDisplayed()

        composeRule.runOnIdle {
            activeDialog =
                FridgeDialogState.Create(
                    nameInput = "Tủ bếp chính",
                    errorMessage = "Tên tủ lạnh đã tồn tại",
                )
        }

        composeRule.onNodeWithText("Tên tủ lạnh đã tồn tại").assertIsDisplayed()
        val counterBounds = composeRule.onNodeWithText("12/100").assertIsDisplayed().getUnclippedBoundsInRoot()
        val ctaBounds = composeRule.onNodeWithText("Tạo tủ lạnh").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected counter bottom (${counterBounds.bottom}) above pinned CTA top (${ctaBounds.top})",
            counterBounds.bottom <= ctaBounds.top,
        )
    }

    @Test
    fun joinByCodeSheetSubmitsCodeAndShowsError() {
        var codeInput by mutableStateOf("")
        var submitClicks = 0
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Empty(
                            dialog =
                                FridgeDialogState.JoinByCode(
                                    codeInput = codeInput,
                                    errorMessage = if (codeInput == "BADCODE1") "Mã mời không hợp lệ" else null,
                                ),
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = { codeInput = it.uppercase() },
                    onSheetDismiss = {},
                    onSheetSubmit = { submitClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag("fwInviteCodeInput").performTextInput("ABCD2345")
        composeRule.onNodeWithText("Tham gia tủ").performClick()
        assertEquals("ABCD2345", codeInput)
        assertEquals(1, submitClicks)

        composeRule.runOnIdle { codeInput = "BADCODE1" }
        composeRule.onNodeWithText("Mã mời không hợp lệ").assertIsDisplayed()
    }

    @Test
    fun showsLoadingIndicatorInsideJoinButtonWhileJoining() {
        composeRule.setContent {
            FridgeWiseTheme {
                FridgeManagementScreen(
                    state =
                        FridgeManagementUiState.Content(
                            fridges = listOf(Fridge("1", "Tủ bếp chính", FridgeRole.OWNER)),
                            activeFridgeId = "1",
                            inviteCodeInput = "ABCD2345",
                            isJoiningByCode = true,
                        ),
                    onRefresh = {},
                    onCreateClick = {},
                    onSelectFridge = {},
                    onDetailsClick = {},
                    onSheetNameChange = {},
                    onSheetDismiss = {},
                    onSheetSubmit = {},
                )
            }
        }

        composeRule.onNodeWithTag("fwFilterShared").performClick()
        composeRule.onNodeWithTag("fwPrimaryBtnLoading").assertIsDisplayed()
    }
}
