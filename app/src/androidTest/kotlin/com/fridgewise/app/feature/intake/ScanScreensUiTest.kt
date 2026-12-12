package com.fridgewise.app.feature.intake

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.ScanAuditFlag
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanFailure
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanProgressStage
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanReviewSummary
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ScanScreensUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun modeChooser_readyState_rendersOptionsWithoutOverlap() {
        val fridges =
            listOf(
                Fridge("f1", "Tủ bếp chính", FridgeRole.OWNER),
                Fridge("f2", "Tủ phụ", FridgeRole.EDITOR),
            )
        var selectedMode: ScanSourceType? = null
        var switchedFridgeId: String? = null
        composeRule.setContent {
            FridgeWiseTheme {
                ScanModeChooserContent(
                    state = ScanEntryUiState.Ready(fridge = fridges[0], fridges = fridges),
                    onSelectMode = { _, _, mode -> selectedMode = mode },
                    onManageFridges = {},
                    onRetry = {},
                    onSwitchFridge = { switchedFridgeId = it },
                )
            }
        }

        composeRule.onNodeWithText("Chọn chế độ quét").assertIsDisplayed()
        composeRule.onNodeWithText("Đưa thực phẩm vào tủ nhanh chóng bằng AI").assertDoesNotExist()

        composeRule.onNodeWithTag("scanFridgePill_f1").assertDoesNotExist()
        composeRule.onNodeWithTag("scanFridgePill_f2").assertDoesNotExist()
        composeRule.onNodeWithTag("scanManageFridgesPill").assertDoesNotExist()

        val receiptBounds =
            composeRule.onNodeWithTag("scanModeReceipt").assertIsDisplayed().getUnclippedBoundsInRoot()
        val labelBounds =
            composeRule.onNodeWithTag("scanModeLabel").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(receiptBounds.bottom <= labelBounds.top)

        composeRule.onNodeWithTag("scanModeLabel").performClick()
        composeRule.mainClock.advanceTimeBy(ScanChooserMotion.SELECTION_FEEDBACK_DELAY_MILLIS + 50L)
        composeRule.waitForIdle()
        assertEquals(ScanSourceType.PRODUCT_LABEL, selectedMode)
    }

    @Test
    fun scannerScreen_receiptMultipage_clearsHintPillAndMeetsTouchTargets() {
        composeRule.setContent {
            FridgeWiseTheme {
                ScannerScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.RECEIPT,
                            capturedUris = listOf("uri://p1", "uri://p2"),
                        ),
                    hasCameraPermission = true,
                    cameraReady = true,
                    onClose = {},
                    onSwitchMode = {},
                    onToggleTorch = {},
                    onOpenGallery = {},
                    onOpenSettings = {},
                    onCapture = {},
                    onRemovePage = {},
                    onContinueReceipt = {},
                    cameraPreview = { Box(Modifier.fillMaxSize().background(Color.DarkGray)) },
                )
            }
        }

        composeRule.onNodeWithTag("scanCloseBtn").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("scanShutterBtn").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeRule
            .onNodeWithTag("scanGalleryBtn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Thư viện").assertDoesNotExist()
        composeRule.onNodeWithText("Tem / Nhãn").assertDoesNotExist()

        val hintBounds =
            composeRule
                .onNodeWithText("Đặt hóa đơn phẳng, chụp tối đa 4 đoạn nối tiếp")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        val continueBounds =
            composeRule
                .onNodeWithTag("scanContinueBtn")
                .assertIsDisplayed()
                .assertIsEnabled()
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
                .getUnclippedBoundsInRoot()
        composeRule.onNodeWithText("Tiếp tục (2 ảnh) →").assertDoesNotExist()
        assertTrue(hintBounds.bottom <= continueBounds.top)
        assertEquals(1, composeRule.onAllNodes(hasContentDescription("Xóa ảnh trang 1")).fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodes(hasContentDescription("Xóa ảnh trang 2")).fetchSemanticsNodes().size)
    }

    @Test
    fun scanProcessingScreen_activeAndErrorStates_renderAllStagesAndRetry() {
        var retried = false
        var errorState by mutableStateOf<ScanFailure?>(null)
        composeRule.setContent {
            FridgeWiseTheme {
                ScanProcessingScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.RECEIPT,
                            step = ScanFlowStep.PROCESSING,
                            activeScanId = "scan-1",
                            capturedUris = listOf("uri://p1", "uri://p2"),
                            progressStage = ScanProgressStage.READING_WITH_AI,
                            progressCurrentPage = 2,
                            progressTotalPages = 2,
                            processingError = errorState,
                        ),
                    onBackToScanner = {},
                    onRetryProcess = { retried = true },
                )
            }
        }

        composeRule.onNodeWithText("Đang đọc dữ liệu quét").assertIsDisplayed()
        composeRule.onNodeWithText("Trang 2/2").assertIsDisplayed()
        composeRule.onNodeWithText("AI đang đọc từng dòng sản phẩm…").assertIsDisplayed()

        composeRule.runOnUiThread {
            errorState = ScanFailure.ProviderUnavailable("AI đang quá tải, vui lòng thử lại.")
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Chưa xử lý xong ảnh quét").assertIsDisplayed()
        composeRule.onNodeWithText("Thử xử lý lại").assertIsDisplayed().performClick()
        assertTrue(retried)
    }

    @Test
    fun scanBridgeConfirmScreen_receiptMode_displaysItemsAndCta() {
        val labelItem = sampleItem("1", "Thịt ba chỉ", 563.0, "g", ScanItemReviewStatus.APPROVED)
        val pendingItem =
            sampleItem(
                "2",
                "Coca-Cola",
                2.0,
                "lon",
                ScanItemReviewStatus.PENDING,
                listOf(ScanAuditFlag.UNMATCHED_INGREDIENT),
            )
        var confirmed = false

        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.RECEIPT,
                            step = ScanFlowStep.BRIDGE_CONFIRM,
                            review =
                                ScanReview(
                                    id = "s1",
                                    fridgeId = "f1",
                                    sourceType = ScanSourceType.RECEIPT,
                                    status = ScanStatus.NEEDS_REVIEW,
                                    billStoragePath = null,
                                    billStoragePaths = emptyList(),
                                    merchant = "WinMart+",
                                    purchasedAt = null,
                                    receiptSubtotalVnd = 82185,
                                    receiptDiscountVnd = 0,
                                    receiptLineTotalVnd = 82185,
                                    receiptTotalVnd = 82185,
                                    ocrVersion = null,
                                    errorMessage = null,
                                    confirmedAt = null,
                                    createdAt = "",
                                    reconciliationDeltaVnd = 0,
                                    summary = ScanReviewSummary(2, 1, 1, 0),
                                    items = listOf(labelItem, pendingItem),
                                ),
                        ),
                    onBack = {},
                    onUpdateLabelForm = {},
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = {},
                    onSaveReceiptItemEdit = { _, _, _, _, _, _ -> },
                    onConfirm = { confirmed = true },
                )
            }
        }

        composeRule.onNodeWithText("WinMart+").assertDoesNotExist()
        composeRule.onNodeWithText("Khớp tổng tiền").assertIsDisplayed()
        composeRule.onNodeWithText("Thịt ba chỉ").assertIsDisplayed()
        composeRule.onNodeWithText("Coca-Cola").assertIsDisplayed()
        composeRule.onNodeWithText("Xác nhận đưa 2 món vào tủ").assertIsDisplayed().performClick()
        assertTrue(confirmed)
    }

    @Test
    fun scanBridgeConfirmScreen_productLabelMode_rendersFormWithoutLocationChips() {
        val labelItem = sampleItem("1", "Phi lê ức gà MEATDeli", 563.0, "g", ScanItemReviewStatus.APPROVED)
        var confirmed = false
        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.PRODUCT_LABEL,
                            step = ScanFlowStep.BRIDGE_CONFIRM,
                            review =
                                ScanReview(
                                    id = "s2",
                                    fridgeId = "f1",
                                    sourceType = ScanSourceType.PRODUCT_LABEL,
                                    status = ScanStatus.NEEDS_REVIEW,
                                    billStoragePath = null,
                                    billStoragePaths = emptyList(),
                                    merchant = "MEATDeli",
                                    purchasedAt = null,
                                    receiptSubtotalVnd = 60185,
                                    receiptDiscountVnd = 0,
                                    receiptLineTotalVnd = 60185,
                                    receiptTotalVnd = 60185,
                                    ocrVersion = null,
                                    errorMessage = null,
                                    confirmedAt = null,
                                    createdAt = "",
                                    reconciliationDeltaVnd = 0,
                                    summary = ScanReviewSummary(1, 0, 1, 0),
                                    items = listOf(labelItem),
                                ),
                            labelForm =
                                LabelBridgeForm(
                                    itemId = "1",
                                    name = "Phi lê ức gà MEATDeli",
                                    qtyText = "563",
                                    unit = "g",
                                    expiryDate = "2026-12-09",
                                    priceText = "60185",
                                ),
                        ),
                    onBack = {},
                    onUpdateLabelForm = {},
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = {},
                    onSaveReceiptItemEdit = { _, _, _, _, _, _ -> },
                    onConfirm = { confirmed = true },
                )
            }
        }

        composeRule.onNodeWithText("Kiểm tra tem sản phẩm").assertIsDisplayed()
        composeRule.onNodeWithText("Phi lê ức gà MEATDeli").assertIsDisplayed()
        composeRule.onNodeWithText("09/12/2026").assertIsDisplayed()
        composeRule.onNodeWithTag("labelEditPriceField").assertTextContains("60.185")
        composeRule.onNodeWithText("Tủ mát").assertDoesNotExist()
        composeRule.onNodeWithText("Tủ đông").assertDoesNotExist()
        composeRule.onNodeWithText("Tủ khô").assertDoesNotExist()
        composeRule.onNodeWithText("Đưa vào tủ lạnh").assertIsDisplayed().performClick()
        assertTrue(confirmed)
    }

    @Test
    fun scanBridgeConfirmScreen_productLabelMode_editsUnitExpiryAndPrice() {
        val labelItem = sampleItem("1", "Sữa tươi", 1.0, "lít", ScanItemReviewStatus.APPROVED)
        var form by mutableStateOf(
            LabelBridgeForm(
                itemId = "1",
                name = "Sữa tươi",
                qtyText = "1",
                unit = "lít",
                expiryDate = "2026-12-09",
                priceText = "32000",
            ),
        )
        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.PRODUCT_LABEL,
                            step = ScanFlowStep.BRIDGE_CONFIRM,
                            review =
                                ScanReview(
                                    id = "s2",
                                    fridgeId = "f1",
                                    sourceType = ScanSourceType.PRODUCT_LABEL,
                                    status = ScanStatus.NEEDS_REVIEW,
                                    billStoragePath = null,
                                    billStoragePaths = emptyList(),
                                    merchant = "Vinamilk",
                                    purchasedAt = null,
                                    receiptSubtotalVnd = 32000,
                                    receiptDiscountVnd = 0,
                                    receiptLineTotalVnd = 32000,
                                    receiptTotalVnd = 32000,
                                    ocrVersion = null,
                                    errorMessage = null,
                                    confirmedAt = null,
                                    createdAt = "",
                                    reconciliationDeltaVnd = 0,
                                    summary = ScanReviewSummary(1, 0, 1, 0),
                                    items = listOf(labelItem),
                                ),
                            labelForm = form,
                        ),
                    onBack = {},
                    onUpdateLabelForm = { update -> form = update(form) },
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = {},
                    onSaveReceiptItemEdit = { _, _, _, _, _, _ -> },
                    onConfirm = {},
                )
            }
        }

        composeRule.onNodeWithTag("labelEditUnitDropdownBtn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("labelEditUnitOption_hộp").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("hộp", form.unit)

        composeRule.onNodeWithTag("labelEditClearExpiryBtn").performClick()
        composeRule.waitForIdle()
        assertEquals(null, form.expiryDate)
        composeRule.onNodeWithText("Chưa có HSD — chạm để chọn").assertIsDisplayed()

        composeRule.onNodeWithTag("labelEditPriceField").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("labelEditPriceField").performTextInput("95000")
        composeRule.onNodeWithTag("labelEditPriceField").assertTextContains("95.000")
        assertEquals("95000", form.priceText)
    }

    @Test
    fun putAwayAnimationScreen_savedAndErrorStates_stayInsideScreenBounds() {
        var retried = false
        var savedState by mutableStateOf(true)
        var errorState by mutableStateOf<String?>(null)
        composeRule.setContent {
            FridgeWiseTheme {
                PutAwayAnimationScreen(
                    fridgeName = "Tủ phụ",
                    items =
                        listOf(
                            sampleItem("1", "Thịt ba chỉ", 563.0, "g", ScanItemReviewStatus.APPROVED),
                            sampleItem("2", "Cà chua", 0.5, "kg", ScanItemReviewStatus.APPROVED),
                        ),
                    saved = savedState,
                    savedCount = 2,
                    error = errorState,
                    onRetry = { retried = true },
                    onBack = {},
                )
            }
        }

        val rootBounds = composeRule.onRoot().getUnclippedBoundsInRoot()
        val doneBounds =
            composeRule
                .onNodeWithText("Đã thêm 2 món vào Tủ phụ")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        assertTrue(doneBounds.right <= rootBounds.right)
        composeRule.onNodeWithContentDescription("Đã thêm thực phẩm vào tủ lạnh").assertIsDisplayed()

        composeRule.runOnUiThread {
            savedState = false
            errorState = "Mất kết nối mạng."
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Chưa cất được thực phẩm").assertIsDisplayed()
        composeRule.onNodeWithText("Thử lại").assertIsDisplayed().performClick()
        assertTrue(retried)
    }

    @Test
    fun scanBridgeConfirmScreen_emptyActiveItems_disablesConfirmButton() {
        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.RECEIPT,
                            step = ScanFlowStep.BRIDGE_CONFIRM,
                            review =
                                ScanReview(
                                    id = "s1",
                                    fridgeId = "f1",
                                    sourceType = ScanSourceType.RECEIPT,
                                    status = ScanStatus.NEEDS_REVIEW,
                                    billStoragePath = null,
                                    billStoragePaths = emptyList(),
                                    merchant = "BHX",
                                    purchasedAt = null,
                                    receiptSubtotalVnd = null,
                                    receiptDiscountVnd = null,
                                    receiptLineTotalVnd = null,
                                    receiptTotalVnd = null,
                                    ocrVersion = null,
                                    errorMessage = null,
                                    confirmedAt = null,
                                    createdAt = "",
                                    reconciliationDeltaVnd = null,
                                    summary = ScanReviewSummary(1, 0, 0, 1),
                                    items =
                                        listOf(
                                            sampleItem("1", "Túi nilon", 1.0, "cái", ScanItemReviewStatus.SKIPPED),
                                        ),
                                ),
                        ),
                    onBack = {},
                    onUpdateLabelForm = {},
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = {},
                    onSaveReceiptItemEdit = { _, _, _, _, _, _ -> },
                    onConfirm = {},
                )
            }
        }

        composeRule.onNodeWithText("Không còn món nào để nhập").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun bridgeLabel_expiryDatePicker_togglesInputToCalendarAndConfirms() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val switchToInputDesc =
            context.getString(androidx.compose.material3.R.string.m3c_date_picker_switch_to_input_mode)
        val switchToCalendarDesc =
            context.getString(androidx.compose.material3.R.string.m3c_date_picker_switch_to_calendar_mode)

        var form by mutableStateOf(
            LabelBridgeForm(
                itemId = "item-1",
                name = "Sữa tươi",
                qtyText = "1",
                unit = "lít",
                expiryDate = "2026-12-09",
                priceText = "32000",
            ),
        )
        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.PRODUCT_LABEL,
                            labelForm = form,
                        ),
                    onBack = {},
                    onUpdateLabelForm = { update -> form = update(form) },
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = {},
                    onSaveReceiptItemEdit = { _, _, _, _, _, _ -> },
                    onConfirm = {},
                )
            }
        }

        // Open expiry date picker
        composeRule.onNodeWithText("09/12/2026").performClick()
        composeRule.waitForIdle()

        // Switch from calendar (Picker) -> pencil (Input)
        composeRule.onNodeWithContentDescription(switchToInputDesc).assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Switch from Input -> calendar (Picker)
        composeRule.onNodeWithContentDescription(switchToCalendarDesc).assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Calendar mode is back and confirm works cleanly
        composeRule.onNodeWithContentDescription(switchToInputDesc).assertIsDisplayed()
        composeRule.onNodeWithText("Chọn").performClick()
        composeRule.waitForIdle()

        assertEquals("2026-12-09", form.expiryDate)
    }

    @Test
    fun receiptQuickEditSheet_editsAllFields_selectsUnit_andSavesRawPrice() {
        val original = sampleItem("1", "Thịt ba chỉ", 500.0, "g", ScanItemReviewStatus.APPROVED)
        var editingId by mutableStateOf<String?>("1")
        var savedResult: List<Any?>? = null

        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.RECEIPT,
                            step = ScanFlowStep.BRIDGE_CONFIRM,
                            editingReceiptItemId = editingId,
                            review =
                                ScanReview(
                                    id = "s1",
                                    fridgeId = "f1",
                                    sourceType = ScanSourceType.RECEIPT,
                                    status = ScanStatus.NEEDS_REVIEW,
                                    billStoragePath = null,
                                    billStoragePaths = emptyList(),
                                    merchant = "WinMart+",
                                    purchasedAt = null,
                                    receiptSubtotalVnd = 60185,
                                    receiptDiscountVnd = 0,
                                    receiptLineTotalVnd = 60185,
                                    receiptTotalVnd = 60185,
                                    ocrVersion = null,
                                    errorMessage = null,
                                    confirmedAt = null,
                                    createdAt = "",
                                    reconciliationDeltaVnd = 0,
                                    summary = ScanReviewSummary(1, 0, 1, 0),
                                    items = listOf(original),
                                ),
                        ),
                    onBack = {},
                    onUpdateLabelForm = {},
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = { editingId = it },
                    onSaveReceiptItemEdit = { item, name, qtyText, unit, priceText, expiryDate ->
                        savedResult = listOf(item.id, name, qtyText, unit, priceText, expiryDate)
                        editingId = null
                    },
                    onConfirm = {},
                )
            }
        }

        composeRule.onNodeWithText("Chỉnh sửa thực phẩm").assertIsDisplayed()
        composeRule.onNodeWithText("Cập nhật thông tin món từ hóa đơn").assertIsDisplayed()
        composeRule.onNodeWithTag("quickEditPriceField").assertTextContains("60.185")

        // Edit name
        composeRule.onNodeWithTag("quickEditNameField").performTextClearance()
        composeRule.onNodeWithTag("quickEditNameField").performTextInput("Ức gà phi lê")

        // Edit quantity
        composeRule.onNodeWithTag("quickEditQtyField").performTextClearance()
        composeRule.onNodeWithTag("quickEditQtyField").performTextInput("1.5")

        // Select unit from dropdown
        composeRule.onNodeWithTag("quickEditUnitDropdownBtn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quickEditUnitOption_kg").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Clear expiry date and verify placeholder appears
        composeRule.onNodeWithTag("quickEditClearExpiryBtn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Chưa có HSD — chạm để chọn").assertIsDisplayed()

        // Edit price and verify formatted visual text while saving raw digits
        composeRule.onNodeWithTag("quickEditPriceField").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("quickEditPriceField").performTextInput("125000")
        composeRule.onNodeWithTag("quickEditPriceField").assertTextContains("125.000")

        composeRule.onNodeWithTag("quickEditSaveBtn").performClick()
        composeRule.waitForIdle()

        assertEquals(
            listOf("1", "Ức gà phi lê", "1.5", "kg", "125000", null),
            savedResult,
        )
    }

    @Test
    fun receiptQuickEditSheet_cancelDismissesWithoutSaving() {
        val original = sampleItem("1", "Cà chua", 500.0, "g", ScanItemReviewStatus.APPROVED)
        var editingId by mutableStateOf<String?>("1")
        var saveCalled = false

        composeRule.setContent {
            FridgeWiseTheme {
                ScanBridgeConfirmScreen(
                    state =
                        ScanFlowUiState(
                            fridgeId = "f1",
                            fridgeName = "Tủ nhà",
                            sourceType = ScanSourceType.RECEIPT,
                            step = ScanFlowStep.BRIDGE_CONFIRM,
                            editingReceiptItemId = editingId,
                            review =
                                ScanReview(
                                    id = "s1",
                                    fridgeId = "f1",
                                    sourceType = ScanSourceType.RECEIPT,
                                    status = ScanStatus.NEEDS_REVIEW,
                                    billStoragePath = null,
                                    billStoragePaths = emptyList(),
                                    merchant = "WinMart+",
                                    purchasedAt = null,
                                    receiptSubtotalVnd = 60185,
                                    receiptDiscountVnd = 0,
                                    receiptLineTotalVnd = 60185,
                                    receiptTotalVnd = 60185,
                                    ocrVersion = null,
                                    errorMessage = null,
                                    confirmedAt = null,
                                    createdAt = "",
                                    reconciliationDeltaVnd = 0,
                                    summary = ScanReviewSummary(1, 0, 1, 0),
                                    items = listOf(original),
                                ),
                        ),
                    onBack = {},
                    onUpdateLabelForm = {},
                    onToggleReceiptItemSkip = {},
                    onOpenReceiptItemEditor = { editingId = it },
                    onSaveReceiptItemEdit = { _, _, _, _, _, _ -> saveCalled = true },
                    onConfirm = {},
                )
            }
        }

        composeRule.onNodeWithTag("quickEditCancelBtn").performClick()
        composeRule.waitForIdle()

        assertEquals(null, editingId)
        assertEquals(false, saveCalled)
    }

    private fun sampleItem(
        id: String,
        name: String,
        qty: Double,
        unit: String,
        status: ScanItemReviewStatus,
        flags: List<ScanAuditFlag> = emptyList(),
    ) = ScanItem(
        id = id,
        lineNumber = 1,
        ingredientId = null,
        ingredientName = null,
        rawName = name,
        name = name,
        qtyDisplay = qty,
        unitDisplay = unit,
        qtyBase = null,
        baseUnit = null,
        conversionStatus = ScanConversionStatus.UNKNOWN,
        expiryDate = "2026-12-09",
        expirySource = ScanExpirySource.LABEL,
        purchasedAt = null,
        unitPriceVnd = 60185,
        priceVnd = 60185,
        sourceType = ScanSourceType.RECEIPT,
        matchStatus = ScanItemMatchStatus.AUTO_MATCHED,
        reviewStatus = status,
        skipReason = null,
        auditFlags = flags,
        confidenceScore = 0.96,
    )
}
