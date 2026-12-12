package com.fridgewise.app.feature.inventory.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fridgewise.app.domain.validation.FoodFieldResult
import com.fridgewise.app.domain.validation.FoodInputValidation
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.feature.inventory.domain.DiscardReason
import com.fridgewise.app.feature.inventory.domain.FOOD_NAME_MAX_LENGTH
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.FoodLot
import com.fridgewise.app.feature.inventory.domain.StockChange
import com.fridgewise.app.feature.inventory.domain.stockMutationRequest
import com.fridgewise.app.ui.components.FoodPriceField
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FoodDetailSheets(
    state: FoodDetailUiState.Content,
    onDismiss: () -> Unit,
    onInputChanged: () -> Unit,
    onSaveEdit: (FoodEdit) -> Unit,
    onChangeStock: (StockChange) -> Unit,
    onRetryStock: () -> Unit,
    onOpenDiscard: () -> Unit,
) {
    val sheet = state.activeSheet ?: return
    val submitting by rememberUpdatedState(state.isSubmitting)
    val sheetState =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || !submitting },
        )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FridgeUiTokens.SheetSurface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
        ) {
            val food = state.food
            when (sheet) {
                FoodSheet.NAME -> {
                    NameSheet(food, state, onInputChanged, onSaveEdit)
                }

                FoodSheet.EXPIRY -> {
                    ExpirySheet(food, state, onInputChanged, onSaveEdit)
                }

                FoodSheet.CATEGORY -> {
                    CategorySheet(food, state, onInputChanged, onSaveEdit)
                }

                FoodSheet.PRICE -> {
                    PriceSheet(food, state, onInputChanged, onSaveEdit)
                }

                FoodSheet.STOCK -> {
                    StockSheet(food, state, false, onInputChanged, onChangeStock, onRetryStock, onOpenDiscard)
                }

                FoodSheet.RECOUNT -> {
                    StockSheet(food, state, true, onInputChanged, onChangeStock, onRetryStock, onOpenDiscard)
                }

                FoodSheet.DISCARD -> {
                    DiscardSheet(food, state, onInputChanged, onChangeStock)
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.ExtraBold,
        color = FridgeUiTokens.ForestInk,
        modifier = Modifier.padding(bottom = 16.dp),
    )
}

@Composable
private fun SheetFooter(
    state: FoodDetailUiState.Content,
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
) {
    state.sheetError?.let {
        Text(
            it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp).testTag(FoodDetailTags.SHEET_ERROR),
        )
    }
    Spacer(Modifier.size(16.dp))
    Button(
        onClick = onConfirm,
        enabled = enabled && !state.isSubmitting,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(FoodDetailTags.SHEET_CONFIRM),
        shape = RoundedCornerShape(26.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (destructive) MaterialTheme.colorScheme.error else FridgeUiTokens.Emerald,
            ),
    ) {
        if (state.isSubmitting) {
            CircularProgressIndicator(
                Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NameSheet(
    food: FoodLot,
    state: FoodDetailUiState.Content,
    onInputChanged: () -> Unit,
    onSave: (FoodEdit) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(food.name) }
    val trimmed = name.trim()
    SheetTitle("Đổi tên")
    OutlinedTextField(
        value = name,
        onValueChange = {
            name = it.take(FOOD_NAME_MAX_LENGTH)
            onInputChanged()
        },
        singleLine = true,
        isError = trimmed.isEmpty(),
        supportingText = {
            Text(if (trimmed.isEmpty()) "Tên không được để trống" else "${name.length}/$FOOD_NAME_MAX_LENGTH")
        },
        modifier = Modifier.fillMaxWidth().testTag(FoodDetailTags.SHEET_INPUT),
    )
    SheetFooter(state, "Lưu", trimmed.isNotEmpty() && trimmed != food.name) { onSave(FoodEdit.Rename(trimmed)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpirySheet(
    food: FoodLot,
    state: FoodDetailUiState.Content,
    onInputChanged: () -> Unit,
    onSave: (FoodEdit) -> Unit,
) {
    val initial = food.expiryDate ?: state.today
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial.toUtcMillis())
    val selected = pickerState.selectedDateMillis?.toUtcDate()
    SheetTitle("Hạn sử dụng")
    DatePicker(
        state = pickerState,
        title = null,
        headline = null,
        showModeToggle = false,
        modifier = Modifier.fillMaxWidth(),
    )
    if (selected != null && selected.isBefore(state.today)) {
        Text(
            "Ngày này đã qua — lô sẽ hiển thị \"Hết hạn\"",
            color = WarnFg,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (food.expiryDate != null) {
        TextButton(onClick = {
            onInputChanged()
            onSave(FoodEdit.ClearExpiry)
        }, enabled = !state.isSubmitting) {
            Text("Xóa HSD", color = MaterialTheme.colorScheme.error)
        }
    }
    SheetFooter(state, "Lưu", selected != null && selected != food.expiryDate) {
        selected?.let { onSave(FoodEdit.SetExpiry(it)) }
    }
}

@Composable
private fun CategorySheet(
    food: FoodLot,
    state: FoodDetailUiState.Content,
    onInputChanged: () -> Unit,
    onSave: (FoodEdit) -> Unit,
) {
    var category by rememberSaveable { mutableStateOf(food.category) }
    SheetTitle("Nhóm thực phẩm")
    if (state.categories.isEmpty() && state.sheetError == null) {
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        val options = (state.categories + food.category).distinct()
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(options, key = { it }) { option ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            category = option
                            onInputChanged()
                        }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = category == option, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(option, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    SheetFooter(state, "Lưu", category != food.category) { onSave(FoodEdit.SetCategory(category)) }
}

@Composable
private fun PriceSheet(
    food: FoodLot,
    state: FoodDetailUiState.Content,
    onInputChanged: () -> Unit,
    onSave: (FoodEdit) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(food.priceVnd?.toString().orEmpty()) }
    val result = FoodInputValidation.price(text)
    val price = (result as? FoodFieldResult.Valid)?.value
    SheetTitle("Giá mua")
    FoodPriceField(
        value = text,
        onValueChange = { value ->
            text = value
            onInputChanged()
        },
        modifier = Modifier.fillMaxWidth().testTag(FoodDetailTags.SHEET_INPUT),
        error = (result as? FoodFieldResult.Invalid)?.error,
        enabled = !state.isSubmitting,
        supportingText = "Chỉ sửa được khi lô chưa dùng hoặc bỏ phần nào",
    )
    SheetFooter(state, "Lưu", price != null && price != food.priceVnd) { price?.let { onSave(FoodEdit.SetPrice(it)) } }
}

private enum class StockMode { CONSUME, RECOUNT }

/**
 * V2 stock sheet: a question title, dark pill tabs, a ring that previews what stays after the change,
 * the amount in large type (still typeable), a Potto-style slider and quick buttons.
 */
@Composable
private fun StockSheet(
    food: FoodLot,
    state: FoodDetailUiState.Content,
    startInRecount: Boolean,
    onInputChanged: () -> Unit,
    onChangeStock: (StockChange) -> Unit,
    onRetry: () -> Unit,
    onOpenDiscard: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(if (startInRecount) StockMode.RECOUNT else StockMode.CONSUME) }
    var text by rememberSaveable {
        mutableStateOf(if (startInRecount) food.qty.quantityText() else BigDecimal.ONE.min(food.qty).quantityText())
    }
    val amount = text.toQuantityOrNull()
    val consume = mode == StockMode.CONSUME
    val change = amount?.let { if (consume) StockChange.Consume(it) else StockChange.Recount(it) }
    // F23-C: validate while typing (E3/E7/E8) so a wrong amount locks the button instead of failing on tap.
    val recountToZero = !consume && amount?.signum() == 0
    val validation = change?.let { runCatching { stockMutationRequest(food, it) }.exceptionOrNull() }
    val canSubmit = change != null && validation == null
    val inputError =
        (validation as? FoodError.Validation)
            ?.message
            ?.takeUnless { recountToZero || it == NO_CHANGE_MESSAGE }
    val amountColor =
        when {
            inputError != null -> FridgeUiTokens.ErrorFg
            recountToZero -> WarnFg
            else -> FridgeUiTokens.Emerald
        }
    val sliderMax = if (consume) food.qty else food.qty.max(food.initialQty).multiply(BigDecimal(2))
    val setAmount: (BigDecimal) -> Unit = { value ->
        text = value.max(BigDecimal.ZERO).min(sliderMax).quantityText()
        onInputChanged()
    }

    SheetTitle(if (consume) "Bạn đã dùng bao nhiêu?" else "Trong tủ còn bao nhiêu?")
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StockMode.entries.forEach { option ->
            val selected = mode == option
            Box(
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) FridgeUiTokens.ForestInk else TabIdleBg)
                    .selectable(selected = selected, role = Role.Tab, onClick = {
                        mode = option
                        text =
                            if (option == StockMode.CONSUME) {
                                BigDecimal.ONE.min(food.qty).quantityText()
                            } else {
                                food.qty.quantityText()
                            }
                        onInputChanged()
                    })
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (option == StockMode.CONSUME) "Đã dùng" else "Sửa số lượng",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else FridgeUiTokens.InkSecondary,
                )
            }
        }
    }
    Spacer(Modifier.size(20.dp))

    val after =
        when {
            amount == null -> null
            consume -> food.qty - amount
            else -> amount
        }
    val base = food.initialQty.max(food.qty).max(after ?: BigDecimal.ZERO)
    val afterFraction =
        if (after != null && base.signum() > 0) (after.toFloat() / base.toFloat()).coerceIn(0f, 1f) else 0f
    val nowFraction = if (base.signum() > 0) (food.qty.toFloat() / base.toFloat()).coerceIn(0f, 1f) else 0f
    val afterInvalid = after != null && after.signum() < 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ring(
            fraction = afterFraction,
            size = 116.dp,
            stroke = 12.dp,
            label = "Sau thao tác còn ${after?.quantityText() ?: "?"} ${food.unit}",
            secondaryFraction = nowFraction,
            trackColor = if (inputError != null) FridgeUiTokens.ErrorBg else FridgeUiTokens.SegmentTrack,
        ) {
            Text("còn lại", style = MaterialTheme.typography.labelSmall, color = FridgeUiTokens.InkMuted)
            Text(
                after?.takeIf { it.signum() >= 0 }?.quantityText() ?: "—",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (afterInvalid) MaterialTheme.colorScheme.error else FridgeUiTokens.ForestInk,
            )
            Text(food.unit, style = MaterialTheme.typography.labelSmall, color = FridgeUiTokens.InkMuted)
        }
        Spacer(Modifier.width(20.dp))
        Column {
            Text(
                if (consume) "Đã dùng" else "Số lượng mới",
                style = MaterialTheme.typography.bodySmall,
                color = FridgeUiTokens.InkMuted,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(MAX_QTY_CHARS)
                        onInputChanged()
                    },
                    singleLine = true,
                    textStyle =
                        MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = amountColor,
                        ),
                    cursorBrush = SolidColor(amountColor),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier =
                        Modifier
                            // BasicTextField does not wrap its content: size it to the digits typed.
                            .width((text.length.coerceAtLeast(1) * DIGIT_WIDTH_DP + 6).dp)
                            .testTag(FoodDetailTags.SHEET_INPUT),
                )
                Text(
                    " ${food.unit}",
                    style = MaterialTheme.typography.titleLarge,
                    color = FridgeUiTokens.InkMuted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Text(
                "Hiện có ${food.qty.quantityText()} ${food.unit}",
                style = MaterialTheme.typography.bodySmall,
                color = FridgeUiTokens.InkMuted,
            )
        }
    }
    inputError?.let { InputErrorBox(it) }
    if (recountToZero) {
        RecountZeroHint(
            food = food,
            onUseAll = {
                mode = StockMode.CONSUME
                text = food.qty.quantityText()
                onInputChanged()
            },
            onDiscard = onOpenDiscard,
        )
    }
    Spacer(Modifier.size(12.dp))
    Slider(
        value = (amount ?: BigDecimal.ZERO).min(sliderMax).toFloat(),
        onValueChange = { setAmount(BigDecimal(it.toDouble()).setScale(SLIDER_SCALE, RoundingMode.HALF_UP)) },
        valueRange = 0f..sliderMax.toFloat().coerceAtLeast(MIN_SLIDER_RANGE),
        colors =
            SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = FridgeUiTokens.Emerald,
                inactiveTrackColor = FridgeUiTokens.SegmentTrack,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics { contentDescription = if (consume) "Lượng đã dùng" else "Số lượng mới" },
    )
    Row(Modifier.fillMaxWidth()) {
        Text(
            "0",
            style = MaterialTheme.typography.labelSmall,
            color = FridgeUiTokens.InkMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${sliderMax.quantityText()} ${food.unit}",
            style = MaterialTheme.typography.labelSmall,
            color = FridgeUiTokens.InkMuted,
        )
    }
    Spacer(Modifier.size(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickButton("−1", Modifier.weight(1f)) { setAmount((amount ?: BigDecimal.ZERO) - BigDecimal.ONE) }
        QuickButton("+1", Modifier.weight(1f)) { setAmount((amount ?: BigDecimal.ZERO) + BigDecimal.ONE) }
        if (consume) {
            QuickButton("Một nửa", Modifier.weight(1.4f)) {
                setAmount(food.qty.divide(BigDecimal(2), QUANTITY_SCALE, RoundingMode.DOWN))
            }
            QuickButton("Dùng hết", Modifier.weight(1.4f)) { setAmount(food.qty) }
        }
    }
    if (state.canRetrySubmit) {
        SheetFooter(state, "Thử lại", enabled = true, onConfirm = onRetry)
    } else {
        val shown = amount?.quantityText()
        val label =
            when {
                consume && canSubmit -> "Xác nhận đã dùng $shown ${food.unit}"
                consume -> "Xác nhận"
                canSubmit -> "Cập nhật thành $shown ${food.unit}"
                else -> "Cập nhật số lượng"
            }
        SheetFooter(state, label, canSubmit) { change?.let(onChangeStock) }
    }
}

/** V2 discard sheet: NeatEat-style full-width choice rows; a note field only for "Lý do khác". */
@Composable
private fun DiscardSheet(
    food: FoodLot,
    state: FoodDetailUiState.Content,
    onInputChanged: () -> Unit,
    onChangeStock: (StockChange) -> Unit,
) {
    var reason by rememberSaveable { mutableStateOf<DiscardReason?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    SheetTitle("Vì sao bỏ đi?")
    Text(
        "Toàn bộ ${food.qty.quantityText()} ${food.unit} ${food.name} sẽ rời khỏi tủ.",
        style = MaterialTheme.typography.bodyMedium,
        color = FridgeUiTokens.InkMuted,
        modifier = Modifier.padding(bottom = 14.dp),
    )
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DiscardReason.entries.forEach { option ->
            ChoiceRow(
                emoji = option.emoji(),
                label = if (option == DiscardReason.OTHER) "Lý do khác…" else option.label(),
                selected = reason == option,
                onClick = {
                    reason = option
                    onInputChanged()
                },
            )
        }
    }
    if (reason == DiscardReason.OTHER) {
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it.take(DISCARD_NOTE_CHARS)
                onInputChanged()
            },
            label = { Text("Ghi chú (bắt buộc)") },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag(FoodDetailTags.SHEET_INPUT),
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .background(WarnBg, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Info, contentDescription = null, tint = WarnFg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "Không hoàn tác được · ghi vào báo cáo lãng phí",
            style = MaterialTheme.typography.bodySmall,
            color = WarnFg,
        )
    }
    val ready = reason != null && (reason != DiscardReason.OTHER || note.isNotBlank())
    SheetFooter(
        state,
        "Bỏ đi ${food.qty.quantityText()} ${food.unit}",
        ready,
        destructive = true,
        onConfirm = { confirming = true },
    )
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Bỏ đi toàn bộ?") },
            text = { Text("Bỏ đi toàn bộ ${food.qty.quantityText()} ${food.unit} ${food.name}? Không hoàn tác được.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        reason?.let { picked ->
                            val keptNote = note.takeIf { picked == DiscardReason.OTHER && it.isNotBlank() }
                            onChangeStock(StockChange.Discard(picked, keptNote))
                        }
                    },
                    modifier = Modifier.testTag(FoodDetailTags.DISCARD_DIALOG_CONFIRM),
                ) { Text("Bỏ đi", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun ChoiceRow(
    emoji: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = FridgeUiTokens.ErrorFg
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) DiscardSelectedBg else Color.White)
            .border(
                width = if (selected) 2.dp else 1.5.dp,
                color = if (selected) accent else ChoiceBorder,
                shape = RoundedCornerShape(18.dp),
            ).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).background(if (selected) Color.White else TabIdleBg, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(emoji, style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) accent else FridgeUiTokens.InkPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        } else {
            Box(Modifier.size(22.dp).border(2.dp, RadioIdle, CircleShape))
        }
    }
}

@Composable
private fun QuickButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = TabIdleBg, contentColor = FridgeUiTokens.ForestInk),
        elevation = null,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
}

private val TabIdleBg = Color(0xFFF1F4F2)
private val ChoiceBorder = Color(0xFFE6ECE8)
private val RadioIdle = Color(0xFFC7D3CC)
private val DiscardSelectedBg = Color(0xFFFDF0EF)
private const val SLIDER_SCALE = 1
private const val DIGIT_WIDTH_DP = 27
private const val MIN_SLIDER_RANGE = 0.0001f

/** Potto-style option tile: emoji over label, tinted border and a check when selected. */
@Composable
private fun SelectableTile(
    emoji: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = FridgeUiTokens.Emerald,
) {
    Box(
        modifier
            .heightIn(min = 92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else FridgeUiTokens.CardSurface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else FridgeUiTokens.CardOutline,
                shape = RoundedCornerShape(18.dp),
            ).selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(12.dp),
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.size(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else FridgeUiTokens.InkPrimary,
                textAlign = TextAlign.Center,
            )
        }
        if (selected) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.align(Alignment.TopEnd).size(18.dp),
            )
        }
    }
}

private fun String.toQuantityOrNull(): BigDecimal? = replace(',', '.').trim().toBigDecimalOrNull()

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

private const val QUANTITY_SCALE = 4
private const val MAX_QTY_CHARS = 14
private const val DISCARD_NOTE_CHARS = 200

private const val NO_CHANGE_MESSAGE = "Không có thay đổi"

/** F23-C: inline error shown while typing an invalid amount (the confirm button is locked meanwhile). */
@Composable
private fun InputErrorBox(message: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .background(FridgeUiTokens.ErrorBg, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(FoodDetailTags.INPUT_ERROR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Info,
            contentDescription = null,
            tint = FridgeUiTokens.ErrorFg,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            message,
            color = FridgeUiTokens.ErrorFg,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** F23-C / D4: a recount cannot end the lot; offer the two actions that can. */
@Composable
private fun RecountZeroHint(
    food: FoodLot,
    onUseAll: () -> Unit,
    onDiscard: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .background(WarnBg, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag(FoodDetailTags.RECOUNT_ZERO_HINT),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Info, contentDescription = null, tint = WarnFg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Không sửa về 0 được. Hết lô thì chọn một trong hai:",
                color = WarnFg,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HintAction("Đã dùng hết ${food.qty.quantityText()} ${food.unit}", FridgeUiTokens.EmeraldDeep, onUseAll)
            HintAction("Bỏ đi lô này", FridgeUiTokens.ErrorFg, onDiscard)
        }
    }
}

@Composable
private fun RowScope.HintAction(
    label: String,
    color: Color,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = color),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
