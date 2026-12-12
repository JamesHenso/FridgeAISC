package com.fridgewise.app.feature.intake

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanReviewSummary
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanStatus
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.feature.ingredient.resolveIngredientArtwork
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import com.fridgewise.app.ui.theme.ManropeFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

internal val QUICK_UNITS = listOf("g", "kg", "ml", "lít", "hộp", "gói", "chai", "khay", "quả")
private val CartThumbBg = Color(0xFFF4F7F6)
private val CartStepperBg = Color(0xFFF3F7F6)
private val CartTrashBg = Color(0xFFFFF0EE)
private val CartTrashTint = Color(0xFFD93829)

private object ReceiptConfirmColors {
    val CanvasTop = Color(0xFFEEF6F5)
    val CanvasMid = Color(0xFFF7FAFA)
    val CanvasBottom = Color(0xFFF2F6F5)

    val CardSurface = Color(0xFFFFFFFF)
    val CardSkippedSurface = Color(0xFFFAFAFA)
    val CardBorder = Color(0xFFE2ECEA)
    val ThumbBorder = Color(0xFFE7EFED)
    val StepperBorder = Color(0xFFE0EAE7)
    val ReceiptDash = Color(0xFFD5E1DE)

    val PrimaryTeal = QuickEditSheetColors.PrimaryCta
    val AccentTeal = QuickEditSheetColors.LabelTeal
    val BackButtonBg = Color(0xFFE7F2F0)

    val TextPrimary = QuickEditSheetColors.TextPrimary
    val TextSecondary = QuickEditSheetColors.TextSecondary
    val TextMuted = QuickEditSheetColors.TextPlaceholder
    val ReconcileWarning = Color(0xFFB46914)
}

@Composable
fun ScanBridgeConfirmScreen(
    state: ScanFlowUiState,
    onBack: () -> Unit,
    onUpdateLabelForm: ((LabelBridgeForm) -> LabelBridgeForm) -> Unit,
    onToggleReceiptItemSkip: (ScanItem) -> Unit,
    onOpenReceiptItemEditor: (String?) -> Unit,
    onSaveReceiptItemEdit: (
        item: ScanItem,
        name: String,
        qtyText: String,
        unit: String,
        priceText: String,
        expiryDate: String?,
    ) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    onStepReceiptItemQty: (ScanItem, Int) -> Unit = { _, _ -> },
) {
    ChompSystemBarsEffect(
        lightStatusBars = true,
        lightNavigationBars = true,
        enforceNavContrast = true,
    )
    BackHandler(enabled = !state.isSavingBridgeItem && !state.isConfirming, onBack = onBack)

    val review = state.review
    val editingItem =
        review?.items?.firstOrNull { it.id == state.editingReceiptItemId }
    val activeCount =
        review?.items?.count { it.reviewStatus != ScanItemReviewStatus.SKIPPED } ?: 0

    val isReceipt = state.sourceType == ScanSourceType.RECEIPT
    val rootModifier =
        if (isReceipt) {
            modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                ReceiptConfirmColors.CanvasTop,
                                ReceiptConfirmColors.CanvasMid,
                                ReceiptConfirmColors.CanvasBottom,
                            ),
                    ),
                )
        } else {
            modifier
                .fillMaxSize()
                .background(Color.White)
        }

    Box(
        modifier = rootModifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Surface(
                    onClick = onBack,
                    enabled = !state.isSavingBridgeItem && !state.isConfirming,
                    shape = CircleShape,
                    color = if (isReceipt) ReceiptConfirmColors.BackButtonBg else ScanUiTokens.MintSurface,
                    modifier =
                        Modifier
                            .size(42.dp)
                            .align(Alignment.CenterStart),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_cart_back),
                            contentDescription = stringResource(R.string.scan_processing_back_cd),
                            tint = if (isReceipt) ReceiptConfirmColors.PrimaryTeal else FridgeUiTokens.ForestInk,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 52.dp),
                ) {
                    Text(
                        text =
                            stringResource(
                                if (!isReceipt) {
                                    R.string.scan_bridge_title_label
                                } else {
                                    R.string.scan_bridge_title_receipt
                                },
                            ),
                        fontFamily = if (isReceipt) ManropeFontFamily else null,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isReceipt) ReceiptConfirmColors.TextPrimary else FridgeUiTokens.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isReceipt) {
                        Text(
                            text = stringResource(R.string.scan_bridge_subtitle_label, state.fridgeName),
                            fontSize = 12.sp,
                            color = FridgeUiTokens.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (editingItem == null) {
                state.bridgeError?.let { errorMessage ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = FridgeUiTokens.ErrorBg,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = errorMessage,
                            color = FridgeUiTokens.ErrorFg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            if (state.sourceType != ScanSourceType.RECEIPT && state.labelForm != null) {
                LabelBridgeContent(
                    form = state.labelForm,
                    isBusy = state.isSavingBridgeItem || state.isConfirming,
                    showValidationErrors = !state.bridgeError.isNullOrBlank(),
                    onUpdateForm = onUpdateLabelForm,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                )
                HorizontalDivider(thickness = 1.dp, color = QuickEditSheetColors.DividerSubtle)
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(Color.White)
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                ) {
                    CartConfirmCtaButton(
                        activeCount = activeCount,
                        isReceipt = false,
                        isSaving = state.isSavingBridgeItem,
                        isConfirming = state.isConfirming,
                        onConfirm = onConfirm,
                    )
                }
            } else if (review != null) {
                ReceiptBridgeContent(
                    review = review,
                    activeCount = activeCount,
                    isBusy = state.isSavingBridgeItem,
                    isConfirming = state.isConfirming,
                    onToggleSkip = onToggleReceiptItemSkip,
                    onStepQty = onStepReceiptItemQty,
                    onEditItem = { onOpenReceiptItemEditor(it.id) },
                    onConfirm = onConfirm,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }

    if (editingItem != null) {
        ReceiptItemQuickEditSheet(
            item = editingItem,
            isSaving = state.isSavingBridgeItem,
            errorMessage = state.bridgeError,
            onDismiss = { onOpenReceiptItemEditor(null) },
            onSave = { name, qtyText, unit, priceText, expiryDate ->
                onSaveReceiptItemEdit(editingItem, name, qtyText, unit, priceText, expiryDate)
            },
        )
    }
}

@Composable
private fun LabelBridgeContent(
    form: LabelBridgeForm,
    isBusy: Boolean,
    showValidationErrors: Boolean,
    onUpdateForm: ((LabelBridgeForm) -> LabelBridgeForm) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val previewPrice = form.priceText.toLongOrNull()

    Column(
        modifier =
            modifier
                .background(Color.White)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp)
                .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = QuickEditSheetColors.InputSurface,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {},
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FoodThumbnailBox(
                    name = form.name,
                    imageUrl = form.imageUrl,
                    imageAsset = form.imageAsset,
                    dimmed = false,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = form.name.ifBlank { stringResource(R.string.scan_bridge_field_name) },
                        fontFamily = ManropeFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = QuickEditSheetColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val qtySummary =
                        buildString {
                            if (form.qtyText.isNotBlank()) {
                                append(form.qtyText)
                                if (form.unit.isNotBlank()) {
                                    append(" ")
                                    append(form.unit)
                                }
                            }
                        }
                    if (qtySummary.isNotEmpty()) {
                        Text(
                            text = qtySummary,
                            fontFamily = ManropeFontFamily,
                            fontSize = 12.5.sp,
                            color = QuickEditSheetColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (previewPrice != null) {
                    Text(
                        text = "${formatVnd(previewPrice)} đ",
                        fontFamily = ManropeFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = QuickEditSheetColors.PrimaryCta,
                    )
                }
            }
        }

        FoodItemFormFields(
            name = form.name,
            qtyText = form.qtyText,
            unit = form.unit,
            priceText = form.priceText,
            expiryDate = form.expiryDate,
            enabled = !isBusy,
            showValidationErrors = showValidationErrors,
            onNameChange = { next -> onUpdateForm { it.copy(name = next) } },
            onQtyChange = { next -> onUpdateForm { it.copy(qtyText = next) } },
            onUnitChange = { next -> onUpdateForm { it.copy(unit = next) } },
            onPriceChange = { next ->
                val digits = next.filter { ch -> ch.isDigit() }
                onUpdateForm { it.copy(priceText = digits) }
            },
            onOpenExpiryPicker = { showDatePicker = true },
            onClearExpiry = { onUpdateForm { it.copy(expiryDate = null) } },
            testTagPrefix = "labelEdit",
        )
    }

    if (showDatePicker) {
        ExpiryDatePickerDialog(
            initialIsoDate = form.expiryDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { isoDate ->
                onUpdateForm { it.copy(expiryDate = isoDate) }
                showDatePicker = false
            },
        )
    }
}

@Composable
private fun ReceiptBridgeContent(
    review: ScanReview,
    activeCount: Int,
    isBusy: Boolean,
    isConfirming: Boolean,
    onToggleSkip: (ScanItem) -> Unit,
    onStepQty: (ScanItem, Int) -> Unit,
    onEditItem: (ScanItem) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        LazyColumn(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(review.items, key = { _, item -> item.id }) { index, item ->
                ReceiptCartItemRow(
                    item = item,
                    index = index,
                    isBusy = isBusy,
                    onToggleSkip = { onToggleSkip(item) },
                    onStepQty = { delta -> onStepQty(item, delta) },
                    onEdit = { onEditItem(item) },
                )
            }
        }

        ReceiptCartBottomSection(
            review = review,
            activeCount = activeCount,
            isBusy = isBusy,
            isConfirming = isConfirming,
            onConfirm = onConfirm,
        )
    }
}

@Composable
private fun ReceiptCartItemRow(
    item: ScanItem,
    index: Int,
    isBusy: Boolean,
    onToggleSkip: () -> Unit,
    onStepQty: (Int) -> Unit,
    onEdit: () -> Unit,
) {
    val isSkipped = item.reviewStatus == ScanItemReviewStatus.SKIPPED

    var visible by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        delay(index.coerceAtMost(8) * 45L)
        visible = true
    }
    val entranceAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "cartRowAlpha",
    )
    val entranceTranslationY by animateFloatAsState(
        targetValue = if (visible) 0f else 18f,
        animationSpec = tween(durationMillis = 220),
        label = "cartRowSlideY",
    )

    val density = LocalDensity.current
    val revealWidthPx = with(density) { 76.dp.toPx() }
    val offsetX = remember(item.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val revealProgress = (-offsetX.value / revealWidthPx).coerceIn(0f, 1f)
    val trashScale = 0.75f + 0.25f * revealProgress
    val cardShape = RoundedCornerShape(16.dp)

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = entranceAlpha
                    translationY = entranceTranslationY
                }.clip(cardShape)
                .border(1.dp, ReceiptConfirmColors.CardBorder, cardShape)
                .background(if (isSkipped) ReceiptConfirmColors.BackButtonBg else CartTrashBg),
    ) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(76.dp)
                    .matchParentSize()
                    .clickable(enabled = !isBusy) {
                        onToggleSkip()
                        scope.launch {
                            offsetX.animateTo(0f, tween(180))
                        }
                    }.testTag("receiptSwipeTrash_${item.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_cart_trash),
                contentDescription =
                    stringResource(
                        if (isSkipped) R.string.scan_bridge_restore_cd else R.string.scan_bridge_trash_cd,
                        item.name,
                    ),
                tint = if (isSkipped) ReceiptConfirmColors.PrimaryTeal else CartTrashTint,
                modifier =
                    Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = trashScale
                            scaleY = trashScale
                        },
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .clip(cardShape)
                    .background(
                        if (isSkipped) {
                            ReceiptConfirmColors.CardSkippedSurface
                        } else {
                            ReceiptConfirmColors.CardSurface
                        },
                    ).pointerInput(item.id, isBusy) {
                        if (isBusy) return@pointerInput
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    val target = (offsetX.value + dragAmount).coerceIn(-revealWidthPx, 0f)
                                    offsetX.snapTo(target)
                                }
                            },
                            onDragEnd = {
                                scope.launch {
                                    val target =
                                        if (offsetX.value < -revealWidthPx * 0.4f) {
                                            -revealWidthPx
                                        } else {
                                            0f
                                        }
                                    offsetX.animateTo(target, tween(180))
                                }
                            },
                            onDragCancel = {
                                scope.launch { offsetX.animateTo(0f, tween(180)) }
                            },
                        )
                    }.clickable(enabled = !isBusy) {
                        if (offsetX.value < -4f) {
                            scope.launch { offsetX.animateTo(0f, tween(180)) }
                        } else {
                            onEdit()
                        }
                    }.testTag("receiptItemRow_${item.id}")
                    .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            FoodThumbnailBox(
                name = item.name,
                imageUrl = item.imageUrl,
                imageAsset = item.imageAsset,
                dimmed = isSkipped,
                size = 56.dp,
            )

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.name,
                    fontFamily = ManropeFontFamily,
                    fontSize = 15.5.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSkipped) ReceiptConfirmColors.TextMuted else ReceiptConfirmColors.TextPrimary,
                    textDecoration = if (isSkipped) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (isSkipped) {
                    Text(
                        text = stringResource(R.string.scan_bridge_status_skipped),
                        fontFamily = ManropeFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ReceiptConfirmColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val qtyUnitText =
                    buildString {
                        item.qtyDisplay?.let { append(formatQty(it)) }
                        if (!item.unitDisplay.isNullOrBlank()) {
                            if (isNotEmpty()) append(" ")
                            append(item.unitDisplay)
                        }
                    }
                val expiryLabel =
                    item.expiryDate?.takeIf { it.isNotBlank() }?.let { "HSD ${formatDisplayDate(it)}" }
                        ?: stringResource(R.string.scan_bridge_expiry_short_empty)
                val detailText =
                    if (qtyUnitText.isNotEmpty()) {
                        "$qtyUnitText · $expiryLabel"
                    } else {
                        expiryLabel
                    }
                Text(
                    text = detailText,
                    fontFamily = ManropeFontFamily,
                    fontSize = 12.5.sp,
                    color = ReceiptConfirmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = CartStepperBg,
                    border = BorderStroke(1.dp, ReceiptConfirmColors.StepperBorder),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isBusy && !isSkipped) { onStepQty(-1) }
                                    .testTag("receiptStepperMinus_${item.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cart_minus),
                                contentDescription =
                                    stringResource(R.string.scan_bridge_stepper_decrease_cd, item.name),
                                tint =
                                    if (isSkipped) {
                                        ReceiptConfirmColors.TextMuted.copy(alpha = 0.5f)
                                    } else {
                                        ReceiptConfirmColors.TextSecondary
                                    },
                                modifier = Modifier.size(14.dp),
                            )
                        }

                        AnimatedContent(
                            targetState = formatStepperQty(item.qtyDisplay),
                            transitionSpec = {
                                fadeIn(tween(140)) togetherWith fadeOut(tween(120))
                            },
                            label = "stepperQty",
                        ) { qtyLabel ->
                            Box(
                                modifier = Modifier.defaultMinSize(minWidth = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = qtyLabel,
                                    fontFamily = ManropeFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color =
                                        if (isSkipped) {
                                            ReceiptConfirmColors.TextMuted
                                        } else {
                                            ReceiptConfirmColors.TextPrimary
                                        },
                                )
                            }
                        }

                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isBusy && !isSkipped) { onStepQty(1) }
                                    .testTag("receiptStepperPlus_${item.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cart_plus),
                                contentDescription =
                                    stringResource(R.string.scan_bridge_stepper_increase_cd, item.name),
                                tint =
                                    if (isSkipped) {
                                        ReceiptConfirmColors.TextMuted.copy(alpha = 0.5f)
                                    } else {
                                        ReceiptConfirmColors.PrimaryTeal
                                    },
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = item.priceVnd,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(120))
                    },
                    label = "itemPriceVnd",
                ) { price ->
                    Text(
                        text = price?.let { "${formatVnd(it)} đ" } ?: "—",
                        fontFamily = ManropeFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color =
                            if (isSkipped) {
                                ReceiptConfirmColors.TextMuted
                            } else {
                                ReceiptConfirmColors.PrimaryTeal
                            },
                        textDecoration = if (isSkipped) TextDecoration.LineThrough else TextDecoration.None,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiptCartBottomSection(
    review: ScanReview,
    activeCount: Int,
    isBusy: Boolean,
    isConfirming: Boolean,
    onConfirm: () -> Unit,
) {
    val totalVnd =
        review.receiptLineTotalVnd
            ?: review.items
                .filter { it.reviewStatus != ScanItemReviewStatus.SKIPPED }
                .sumOf { it.priceVnd ?: 0L }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val path =
                            buildPerforatedReceiptPath(
                                width = size.width,
                                height = size.height,
                                topRadius = 18.dp.toPx(),
                                toothWidth = 12.dp.toPx(),
                                toothHeight = 5.dp.toPx(),
                            )
                        drawPath(path = path, color = ReceiptConfirmColors.CardSurface)
                        drawPath(
                            path = path,
                            color = ReceiptConfirmColors.CardBorder,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 21.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.scan_bridge_summary_title),
                    fontFamily = ManropeFontFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ReceiptConfirmColors.AccentTeal,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.scan_bridge_summary_ready_label),
                        fontFamily = ManropeFontFamily,
                        fontSize = 13.sp,
                        color = ReceiptConfirmColors.TextSecondary,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.scan_bridge_summary_ready_value,
                                activeCount,
                                review.items.size,
                            ),
                        fontFamily = ManropeFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ReceiptConfirmColors.TextPrimary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.scan_bridge_summary_reconcile_label),
                        fontFamily = ManropeFontFamily,
                        fontSize = 13.sp,
                        color = ReceiptConfirmColors.TextSecondary,
                    )
                    val delta = review.reconciliationDeltaVnd
                    val (reconcileText, reconcileColor) =
                        when {
                            delta == null -> {
                                "—" to ReceiptConfirmColors.TextMuted
                            }

                            abs(delta) <= 1_000L -> {
                                stringResource(R.string.scan_bridge_math_ok) to ReceiptConfirmColors.PrimaryTeal
                            }

                            else -> {
                                stringResource(R.string.scan_bridge_math_mismatch, formatVnd(abs(delta))) to
                                    ReceiptConfirmColors.ReconcileWarning
                            }
                        }
                    Text(
                        text = reconcileText,
                        fontFamily = ManropeFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = reconcileColor,
                    )
                }
                Canvas(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .height(1.dp),
                ) {
                    drawLine(
                        color = ReceiptConfirmColors.ReceiptDash,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.scan_bridge_summary_total_label),
                        fontFamily = ManropeFontFamily,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ReceiptConfirmColors.TextPrimary,
                    )
                    AnimatedContent(
                        targetState = totalVnd,
                        transitionSpec = {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                        },
                        label = "receiptTotalPrice",
                    ) { total ->
                        Text(
                            text = "${formatVnd(total)} đ",
                            fontFamily = ManropeFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = ReceiptConfirmColors.PrimaryTeal,
                        )
                    }
                }
            }
        }

        CartConfirmCtaButton(
            activeCount = activeCount,
            isReceipt = true,
            isSaving = isBusy,
            isConfirming = isConfirming,
            onConfirm = onConfirm,
        )
    }
}

private fun buildPerforatedReceiptPath(
    width: Float,
    height: Float,
    topRadius: Float,
    toothWidth: Float,
    toothHeight: Float,
): Path {
    val r = topRadius.coerceAtMost(width / 2f).coerceAtMost((height - toothHeight).coerceAtLeast(0f))
    val baseY = (height - toothHeight).coerceAtLeast(r)
    val count = (width / toothWidth).toInt().coerceAtLeast(1)
    val step = width / count
    val halfStep = step / 2f

    return Path().apply {
        moveTo(0f, r)
        arcTo(
            rect = Rect(0f, 0f, r * 2f, r * 2f),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
        lineTo(width - r, 0f)
        arcTo(
            rect = Rect(width - r * 2f, 0f, width, r * 2f),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
        lineTo(width, baseY)
        for (i in count - 1 downTo 0) {
            val rightX = (i + 1) * step
            val midX = rightX - halfStep
            val leftX = i * step
            lineTo(midX, height)
            lineTo(leftX, baseY)
        }
        close()
    }
}

@Composable
private fun CartConfirmCtaButton(
    activeCount: Int,
    isReceipt: Boolean,
    isSaving: Boolean,
    isConfirming: Boolean,
    onConfirm: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "ctaPressScale",
    )

    Button(
        onClick = onConfirm,
        enabled = activeCount > 0 && !isSaving && !isConfirming,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = QuickEditSheetColors.PrimaryCta,
                contentColor = Color.White,
                disabledContainerColor = QuickEditSheetColors.PrimaryCtaDisabled,
                disabledContentColor = Color.White,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(if (isReceipt) 54.dp else 52.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
    ) {
        if (isSaving) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            val ctaText =
                when {
                    activeCount <= 0 -> stringResource(R.string.scan_bridge_cta_empty)
                    !isReceipt -> stringResource(R.string.scan_bridge_cta_label)
                    else -> stringResource(R.string.scan_bridge_cta_receipt, activeCount)
                }
            Text(
                text = ctaText,
                fontFamily = ManropeFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun FoodThumbnailBox(
    name: String,
    imageUrl: String?,
    imageAsset: String?,
    dimmed: Boolean,
    size: androidx.compose.ui.unit.Dp = 64.dp,
) {
    val fallbackPainter =
        painterResource(
            resolveIngredientArtwork(
                name = name,
                imageAsset = imageAsset,
                category = null,
            ),
        )
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(shape)
                .background(CartThumbBg)
                .border(1.dp, ReceiptConfirmColors.ThumbBorder, shape)
                .graphicsLayer { alpha = if (dimmed) 0.45f else 1f },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            placeholder = fallbackPainter,
            fallback = fallbackPainter,
            error = fallbackPainter,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpiryDatePickerDialog(
    initialIsoDate: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val initialMillis = parseIsoDateToUtcMillis(initialIsoDate)
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Clear focus and hide IME when returning from text input mode to calendar mode.
    LaunchedEffect(datePickerState.displayMode) {
        if (datePickerState.displayMode == DisplayMode.Picker) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = Color.White),
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = datePickerState.selectedDateMillis
                    if (selected != null) {
                        onConfirm(formatUtcMillisToIsoDate(selected))
                    } else {
                        onDismiss()
                    }
                },
            ) {
                Text(
                    text = stringResource(R.string.scan_bridge_date_confirm),
                    color = QuickEditSheetColors.PrimaryCta,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.scan_bridge_action_cancel),
                    color = QuickEditSheetColors.TextSecondary,
                )
            }
        },
    ) {
        // Key by displayMode to bypass Material3 DatePicker's AnimatedContent SizeTransform,
        // which flickers continuously when switching from DisplayMode.Input back to DisplayMode.Picker.
        key(datePickerState.displayMode) {
            DatePicker(
                state = datePickerState,
                colors =
                    DatePickerDefaults.colors(
                        containerColor = Color.White,
                        selectedDayContainerColor = QuickEditSheetColors.PrimaryCta,
                        selectedDayContentColor = Color.White,
                        todayDateBorderColor = QuickEditSheetColors.LabelTeal,
                        todayContentColor = QuickEditSheetColors.LabelTeal,
                    ),
            )
        }
    }
}

private fun formatStepperQty(qty: Double?): String {
    if (qty == null) return "—"
    val asLong = qty.toLong()
    return if (qty == asLong.toDouble() && asLong in 1L..9L) {
        "0$asLong"
    } else {
        formatQty(qty)
    }
}

internal fun formatQty(qty: Double): String {
    val asLong = qty.toLong()
    return if (qty == asLong.toDouble()) {
        asLong.toString()
    } else {
        String.format(Locale.US, "%.3f", qty).trimEnd('0').trimEnd('.')
    }
}

private fun formatVnd(amount: Long): String = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(amount)

internal fun formatDisplayDate(isoDate: String): String {
    val parts = isoDate.split("-")
    return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else isoDate
}

private fun parseIsoDateToUtcMillis(isoDate: String?): Long? {
    if (isoDate.isNullOrBlank()) return null
    val formatter =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    return runCatching { formatter.parse(isoDate)?.time }.getOrNull()
}

private fun formatUtcMillisToIsoDate(millis: Long): String {
    val formatter =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    return formatter.format(Date(millis))
}

@Preview(name = "Bridge Label · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun BridgeLabelPreview() {
    val item =
        ScanItem(
            id = "i1",
            lineNumber = 1,
            ingredientId = "ing1",
            ingredientName = "Thịt ba chỉ",
            rawName = "Thịt ba rọi MEATDeli",
            name = "Thịt ba chỉ",
            qtyDisplay = 563.0,
            unitDisplay = "g",
            qtyBase = 563.0,
            baseUnit = "g",
            conversionStatus = ScanConversionStatus.EXACT,
            expiryDate = "2026-12-05",
            expirySource = ScanExpirySource.LABEL,
            purchasedAt = "2026-12-01T00:00:00Z",
            unitPriceVnd = 106900,
            priceVnd = 60185,
            sourceType = ScanSourceType.PRODUCT_LABEL,
            matchStatus = ScanItemMatchStatus.AUTO_MATCHED,
            reviewStatus = ScanItemReviewStatus.APPROVED,
            skipReason = null,
            auditFlags = emptyList(),
            confidenceScore = 0.96,
        )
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
                            id = "s1",
                            fridgeId = "f1",
                            sourceType = ScanSourceType.PRODUCT_LABEL,
                            status = ScanStatus.NEEDS_REVIEW,
                            billStoragePath = null,
                            billStoragePaths = emptyList(),
                            merchant = "MEATDeli",
                            purchasedAt = null,
                            receiptSubtotalVnd = null,
                            receiptDiscountVnd = null,
                            receiptLineTotalVnd = 60185,
                            receiptTotalVnd = 60185,
                            ocrVersion = null,
                            errorMessage = null,
                            confirmedAt = null,
                            createdAt = "",
                            reconciliationDeltaVnd = 0,
                            summary = ScanReviewSummary(1, 0, 1, 0),
                            items = listOf(item),
                        ),
                    labelForm =
                        LabelBridgeForm(
                            itemId = "i1",
                            name = "Thịt ba chỉ",
                            qtyText = "563",
                            unit = "g",
                            expiryDate = "2026-12-05",
                            priceText = "60185",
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
