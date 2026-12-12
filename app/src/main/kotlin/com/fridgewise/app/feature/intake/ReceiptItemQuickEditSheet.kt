package com.fridgewise.app.feature.intake

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.ScanConversionStatus
import com.fridgewise.app.domain.model.ScanExpirySource
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemMatchStatus
import com.fridgewise.app.domain.model.ScanItemReviewStatus
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.feature.recipe.pressScaleAnimation
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import com.fridgewise.app.ui.theme.ManropeFontFamily
import kotlinx.coroutines.launch

internal object QuickEditSheetColors {
    val SheetSurface = Color(0xFFFFFFFF)
    val Scrim = Color.Black.copy(alpha = 0.42f)
    val DragHandle = Color(0xFFD5DDD9)
    val DividerSubtle = Color(0xFFF0F3F2)

    val LabelTeal = Color(0xFF3E948C)

    val InputSurface = Color(0xFFF4F6F6)
    val InputSurfaceFocused = Color(0xFFEFF6F5)
    val InputFocusBorder = Color(0xFF4B9C94)
    val InputErrorSurface = Color(0xFFFFF5F4)
    val InputErrorBorder = Color(0xFFC93B32)

    val TextPrimary = Color(0xFF1D2B27)
    val TextSecondary = Color(0xFF6B7974)
    val TextPlaceholder = Color(0xFF8C9994)
    val UnitDivider = Color(0xFFE0E6E4)

    val PrimaryCta = Color(0xFF2D857D)
    val PrimaryCtaPressed = Color(0xFF236B64)
    val PrimaryCtaDisabled = Color(0xFF9AC5C0)
    val SecondaryCta = Color(0xFFF1F4F3)
    val SecondaryCtaPressed = Color(0xFFE3E9E7)
    val SecondaryCtaText = Color(0xFF283631)

    val ErrorBannerBg = Color(0xFFFFEFEF)
    val ErrorBannerText = Color(0xFFB92D24)
    val DropdownSelectedBg = Color(0xFFEBF5F3)
}

private object QuickEditSheetDimens {
    val SheetTopRadius = 28.dp
    val FieldRadius = 12.dp
    val DropdownRadius = 14.dp
    val HorizontalPadding = 24.dp
    val DragHandleWidth = 36.dp
    val DragHandleHeight = 4.dp
    val FieldSpacing = 16.dp
    val LabelToInputGap = 7.dp
    val InputMinHeight = 48.dp
    val ButtonHeight = 50.dp
}

private object QuickEditSheetTypography {
    val Title =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.3).sp,
        )

    val Subtitle =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
        )

    val FieldLabel =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.1.sp,
        )

    val InputValue =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        )

    val ActionLabel =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        )

    val ErrorText =
        TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
}

/**
 * Thousand-separator [VisualTransformation] for Vietnamese Dong amounts (e.g. `60185` -> `60.185`)
 * without mutating the underlying raw digits state passed to business logic.
 */
internal class ThousandSeparatorVisualTransformation(
    private val separator: Char = '.',
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val n = raw.length
        if (n == 0) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val builder = StringBuilder(n + n / 3)
        val origToTrans = IntArray(n + 1)
        val transToOrig = ArrayList<Int>(n + n / 3 + 1)

        for (i in 0 until n) {
            origToTrans[i] = builder.length
            builder.append(raw[i])
            transToOrig.add(i)
            val remaining = n - 1 - i
            if (remaining > 0 && remaining % 3 == 0) {
                builder.append(separator)
                transToOrig.add(i + 1)
            }
        }
        origToTrans[n] = builder.length
        transToOrig.add(n)

        val formatted = builder.toString()
        val mapping =
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = origToTrans[offset.coerceIn(0, n)]

                override fun transformedToOriginal(offset: Int): Int = transToOrig[offset.coerceIn(0, formatted.length)]
            }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReceiptItemQuickEditSheet(
    item: ScanItem,
    isSaving: Boolean,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        qtyText: String,
        unit: String,
        priceText: String,
        expiryDate: String?,
    ) -> Unit,
) {
    val sheetState =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !isSaving },
        )
    val scope = rememberCoroutineScope()
    var showDatePicker by remember { mutableStateOf(false) }

    var name by remember(item.id) { mutableStateOf(item.name) }
    var qtyText by remember(item.id) { mutableStateOf(item.qtyDisplay?.let(::formatQty).orEmpty()) }
    var unit by remember(item.id) { mutableStateOf(item.unitDisplay ?: "g") }
    var priceText by remember(item.id) { mutableStateOf(item.priceVnd?.toString().orEmpty()) }
    var expiryDate by remember(item.id) { mutableStateOf(item.expiryDate) }

    val dismissWithAnimation: () -> Unit = {
        if (!isSaving) {
            scope
                .launch {
                    sheetState.hide()
                }.invokeOnCompletion {
                    if (!sheetState.isVisible) {
                        onDismiss()
                    }
                }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        dragHandle = null,
        shape =
            RoundedCornerShape(
                topStart = QuickEditSheetDimens.SheetTopRadius,
                topEnd = QuickEditSheetDimens.SheetTopRadius,
            ),
        containerColor = QuickEditSheetColors.SheetSurface,
        contentColor = QuickEditSheetColors.TextPrimary,
        scrimColor = QuickEditSheetColors.Scrim,
        contentWindowInsets = { WindowInsets(0) },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isSaving),
    ) {
        ReceiptItemQuickEditSheetContent(
            name = name,
            qtyText = qtyText,
            unit = unit,
            priceText = priceText,
            expiryDate = expiryDate,
            isSaving = isSaving,
            errorMessage = errorMessage,
            onNameChange = { name = it },
            onQtyChange = { qtyText = it },
            onUnitChange = { unit = it },
            onPriceChange = { next -> priceText = next.filter { ch -> ch.isDigit() } },
            onOpenExpiryPicker = { showDatePicker = true },
            onClearExpiry = { expiryDate = null },
            onCancel = dismissWithAnimation,
            onSave = { onSave(name, qtyText, unit, priceText, expiryDate) },
        )
    }

    if (showDatePicker) {
        ExpiryDatePickerDialog(
            initialIsoDate = expiryDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { isoDate ->
                expiryDate = isoDate
                showDatePicker = false
            },
        )
    }
}

@Composable
internal fun ReceiptItemQuickEditSheetContent(
    name: String,
    qtyText: String,
    unit: String,
    priceText: String,
    expiryDate: String?,
    isSaving: Boolean,
    errorMessage: String?,
    onNameChange: (String) -> Unit,
    onQtyChange: (String) -> Unit,
    onUnitChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onOpenExpiryPicker: () -> Unit,
    onClearExpiry: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    var hasAttemptedSave by remember { mutableStateOf(false) }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(QuickEditSheetColors.SheetSurface)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("quickEditSheet"),
    ) {
        // Drag handle + Header
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = QuickEditSheetDimens.HorizontalPadding),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(
                                width = QuickEditSheetDimens.DragHandleWidth,
                                height = QuickEditSheetDimens.DragHandleHeight,
                            ).clip(CircleShape)
                            .background(QuickEditSheetColors.DragHandle),
                )
            }

            Text(
                text = stringResource(R.string.scan_bridge_edit_sheet_title),
                style = QuickEditSheetTypography.Title,
                color = QuickEditSheetColors.TextPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.scan_bridge_edit_sheet_subtitle),
                style = QuickEditSheetTypography.Subtitle,
                color = QuickEditSheetColors.TextSecondary,
            )
            Spacer(Modifier.height(16.dp))
        }

        // Scrollable form body so small screens & IME resize smoothly without covering CTAs
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = QuickEditSheetDimens.HorizontalPadding)
                    .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(QuickEditSheetDimens.FieldSpacing),
        ) {
            AnimatedVisibility(
                visible = !errorMessage.isNullOrBlank(),
                enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
            ) {
                Surface(
                    shape = RoundedCornerShape(QuickEditSheetDimens.FieldRadius),
                    color = QuickEditSheetColors.ErrorBannerBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = QuickEditSheetTypography.ErrorText,
                        color = QuickEditSheetColors.ErrorBannerText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            FoodItemFormFields(
                name = name,
                qtyText = qtyText,
                unit = unit,
                priceText = priceText,
                expiryDate = expiryDate,
                enabled = !isSaving,
                showValidationErrors = hasAttemptedSave,
                onNameChange = onNameChange,
                onQtyChange = onQtyChange,
                onUnitChange = onUnitChange,
                onPriceChange = onPriceChange,
                onOpenExpiryPicker = onOpenExpiryPicker,
                onClearExpiry = onClearExpiry,
                testTagPrefix = "quickEdit",
            )
        }

        // Pinned Bottom Action Bar
        HorizontalDivider(thickness = 1.dp, color = QuickEditSheetColors.DividerSubtle)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(QuickEditSheetColors.SheetSurface)
                    .padding(horizontal = QuickEditSheetDimens.HorizontalPadding, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryPillButton(
                text = stringResource(R.string.scan_bridge_action_cancel),
                enabled = !isSaving,
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    onCancel()
                },
                modifier = Modifier.weight(0.38f).testTag("quickEditCancelBtn"),
            )

            PrimaryPillButton(
                text = stringResource(R.string.scan_bridge_action_save_changes),
                enabled = !isSaving,
                isLoading = isSaving,
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    hasAttemptedSave = true
                    onSave()
                },
                modifier = Modifier.weight(0.62f).testTag("quickEditSaveBtn"),
            )
        }
    }
}

@Composable
internal fun FoodItemFormFields(
    name: String,
    qtyText: String,
    unit: String,
    priceText: String,
    expiryDate: String?,
    enabled: Boolean,
    showValidationErrors: Boolean,
    onNameChange: (String) -> Unit,
    onQtyChange: (String) -> Unit,
    onUnitChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onOpenExpiryPicker: () -> Unit,
    onClearExpiry: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "quickEdit",
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val nameInvalid = showValidationErrors && name.trim().isEmpty()
    val parsedQty = qtyText.trim().replace(',', '.').toDoubleOrNull()
    val qtyInvalid = showValidationErrors && (parsedQty == null || parsedQty <= 0.0)
    val unitInvalid = showValidationErrors && unit.trim().isEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(QuickEditSheetDimens.FieldSpacing),
    ) {
        // 1. Food Name
        QuickEditFieldSection(
            label = stringResource(R.string.scan_bridge_field_name),
            errorText = if (nameInvalid) stringResource(R.string.scan_bridge_error_name_required) else null,
        ) {
            QuickEditTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = stringResource(R.string.scan_bridge_field_name_hint),
                enabled = enabled,
                isError = nameInvalid,
                keyboardOptions =
                    KeyboardOptions(
                        imeAction = ImeAction.Next,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Next) },
                    ),
                modifier = Modifier.testTag("${testTagPrefix}NameField"),
            )
        }

        // 2. Quantity & Unit
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            QuickEditFieldSection(
                label = stringResource(R.string.scan_bridge_field_qty),
                errorText = if (qtyInvalid) stringResource(R.string.scan_bridge_error_qty_invalid) else null,
                modifier = Modifier.weight(0.42f),
            ) {
                QuickEditTextField(
                    value = qtyText,
                    onValueChange = onQtyChange,
                    placeholder = stringResource(R.string.scan_bridge_field_qty_hint),
                    enabled = enabled,
                    isError = qtyInvalid,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Next) },
                        ),
                    modifier = Modifier.testTag("${testTagPrefix}QtyField"),
                )
            }

            QuickEditFieldSection(
                label = stringResource(R.string.scan_bridge_field_unit),
                errorText = if (unitInvalid) stringResource(R.string.scan_bridge_error_unit_required) else null,
                modifier = Modifier.weight(0.58f),
            ) {
                UnitSelectorInput(
                    unit = unit,
                    enabled = enabled,
                    isError = unitInvalid,
                    onUnitChange = onUnitChange,
                    onNext = { focusManager.moveFocus(FocusDirection.Next) },
                    testTagPrefix = testTagPrefix,
                )
            }
        }

        // 3. Expiry Date
        Column(verticalArrangement = Arrangement.spacedBy(QuickEditSheetDimens.LabelToInputGap)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.scan_bridge_field_expiry),
                    style = QuickEditSheetTypography.FieldLabel,
                    color = QuickEditSheetColors.LabelTeal,
                )
                AnimatedVisibility(
                    visible = expiryDate != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(120)),
                ) {
                    Text(
                        text = stringResource(R.string.scan_bridge_clear_expiry),
                        style = QuickEditSheetTypography.FieldLabel,
                        color = QuickEditSheetColors.LabelTeal,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = enabled) {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onClearExpiry()
                                }.padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("${testTagPrefix}ClearExpiryBtn"),
                    )
                }
            }

            Surface(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    onOpenExpiryPicker()
                },
                enabled = enabled,
                shape = RoundedCornerShape(QuickEditSheetDimens.FieldRadius),
                color = QuickEditSheetColors.InputSurface,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = QuickEditSheetDimens.InputMinHeight)
                        .testTag("${testTagPrefix}ExpiryField"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text =
                            expiryDate?.let(::formatDisplayDate)
                                ?: stringResource(R.string.scan_bridge_field_expiry_empty),
                        style = QuickEditSheetTypography.InputValue,
                        color =
                            if (expiryDate != null) {
                                QuickEditSheetColors.TextPrimary
                            } else {
                                QuickEditSheetColors.TextPlaceholder
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_scan_calendar),
                        contentDescription = null,
                        tint = QuickEditSheetColors.LabelTeal,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 4. Amount (VND)
        QuickEditFieldSection(
            label = stringResource(R.string.scan_bridge_field_price),
        ) {
            QuickEditTextField(
                value = priceText,
                onValueChange = onPriceChange,
                placeholder = stringResource(R.string.scan_bridge_field_price_hint),
                enabled = enabled,
                visualTransformation = remember { ThousandSeparatorVisualTransformation() },
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                    ),
                trailingContent = {
                    Text(
                        text = "đ",
                        style = QuickEditSheetTypography.FieldLabel,
                        color = QuickEditSheetColors.TextSecondary,
                    )
                },
                modifier = Modifier.testTag("${testTagPrefix}PriceField"),
            )
        }
    }
}

@Composable
private fun QuickEditFieldSection(
    label: String,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(QuickEditSheetDimens.LabelToInputGap),
    ) {
        Text(
            text = label,
            style = QuickEditSheetTypography.FieldLabel,
            color = QuickEditSheetColors.LabelTeal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        content()
        AnimatedVisibility(
            visible = !errorText.isNullOrBlank(),
            enter = expandVertically(tween(150)) + fadeIn(tween(150)),
            exit = shrinkVertically(tween(120)) + fadeOut(tween(120)),
        ) {
            Text(
                text = errorText.orEmpty(),
                style = QuickEditSheetTypography.ErrorText,
                color = QuickEditSheetColors.ErrorBannerText,
            )
        }
    }
}

@Composable
private fun QuickEditTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }

    val containerColor by animateColorAsState(
        targetValue =
            when {
                isError -> QuickEditSheetColors.InputErrorSurface
                isFocused -> QuickEditSheetColors.InputSurfaceFocused
                else -> QuickEditSheetColors.InputSurface
            },
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "inputBgColor",
    )

    val borderColor by animateColorAsState(
        targetValue =
            when {
                isError -> QuickEditSheetColors.InputErrorBorder
                isFocused -> QuickEditSheetColors.InputFocusBorder
                else -> Color.Transparent
            },
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "inputBorderColor",
    )

    val shape = RoundedCornerShape(QuickEditSheetDimens.FieldRadius)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = QuickEditSheetTypography.InputValue.copy(color = QuickEditSheetColors.TextPrimary),
        cursorBrush = SolidColor(QuickEditSheetColors.LabelTeal),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier =
            modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused },
        decorationBox = { innerTextField ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = QuickEditSheetDimens.InputMinHeight)
                        .clip(shape)
                        .background(containerColor)
                        .border(BorderStroke(1.5.dp, borderColor), shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = QuickEditSheetTypography.InputValue,
                            color = QuickEditSheetColors.TextPlaceholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (trailingContent != null) {
                    Spacer(Modifier.size(8.dp))
                    trailingContent()
                }
            }
        },
    )
}

@Composable
private fun UnitSelectorInput(
    unit: String,
    enabled: Boolean,
    isError: Boolean,
    onUnitChange: (String) -> Unit,
    onNext: () -> Unit,
    testTagPrefix: String,
) {
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "unitChevronRotation",
    )
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Box(modifier = Modifier.fillMaxWidth()) {
        QuickEditTextField(
            value = unit,
            onValueChange = onUnitChange,
            placeholder = stringResource(R.string.scan_bridge_field_unit_hint),
            enabled = enabled,
            isError = isError,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            trailingContent = {
                Box(
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(enabled = enabled) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                expanded = !expanded
                            }.testTag("${testTagPrefix}UnitDropdownBtn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fridge_chevron_down),
                        contentDescription = stringResource(R.string.scan_bridge_unit_dropdown_cd),
                        tint = QuickEditSheetColors.LabelTeal,
                        modifier =
                            Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            },
            modifier = Modifier.testTag("${testTagPrefix}UnitField"),
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(QuickEditSheetDimens.DropdownRadius),
            containerColor = QuickEditSheetColors.SheetSurface,
        ) {
            QUICK_UNITS.forEach { option ->
                val isSelected = unit.trim().equals(option, ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            style = QuickEditSheetTypography.InputValue,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color =
                                if (isSelected) {
                                    QuickEditSheetColors.LabelTeal
                                } else {
                                    QuickEditSheetColors.TextPrimary
                                },
                        )
                    },
                    trailingIcon =
                        if (isSelected) {
                            {
                                Icon(
                                    painter = painterResource(R.drawable.ic_fridge_check),
                                    contentDescription = null,
                                    tint = QuickEditSheetColors.LabelTeal,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            null
                        },
                    onClick = {
                        onUnitChange(option)
                        expanded = false
                    },
                    modifier =
                        Modifier
                            .background(
                                if (isSelected) QuickEditSheetColors.DropdownSelectedBg else Color.Transparent,
                            ).testTag("${testTagPrefix}UnitOption_$option"),
                )
            }
        }
    }
}

@Composable
private fun SecondaryPillButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val containerColor by animateColorAsState(
        targetValue =
            if (isPressed) {
                QuickEditSheetColors.SecondaryCtaPressed
            } else {
                QuickEditSheetColors.SecondaryCta
            },
        animationSpec = tween(durationMillis = 120),
        label = "secondaryBtnBg",
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = QuickEditSheetColors.SecondaryCtaText,
                disabledContainerColor = QuickEditSheetColors.SecondaryCta.copy(alpha = 0.6f),
                disabledContentColor = QuickEditSheetColors.TextSecondary,
            ),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier =
            modifier
                .height(QuickEditSheetDimens.ButtonHeight)
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.97f),
    ) {
        Text(
            text = text,
            style = QuickEditSheetTypography.ActionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PrimaryPillButton(
    text: String,
    enabled: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val containerColor by animateColorAsState(
        targetValue =
            if (isPressed) {
                QuickEditSheetColors.PrimaryCtaPressed
            } else {
                QuickEditSheetColors.PrimaryCta
            },
        animationSpec = tween(durationMillis = 120),
        label = "primaryBtnBg",
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = Color.White,
                disabledContainerColor = QuickEditSheetColors.PrimaryCtaDisabled,
                disabledContentColor = Color.White,
            ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier =
            modifier
                .height(QuickEditSheetDimens.ButtonHeight)
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.97f),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Text(
                text = text,
                style = QuickEditSheetTypography.ActionLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(name = "Quick Edit Sheet · Light", showBackground = true, widthDp = 390)
@Composable
private fun ReceiptItemQuickEditSheetPreview() {
    FridgeWiseTheme {
        ReceiptItemQuickEditSheetContent(
            name = "Thịt ba rọi rút sườn MEATDeli",
            qtyText = "500",
            unit = "g",
            priceText = "85000",
            expiryDate = "2026-12-09",
            isSaving = false,
            errorMessage = null,
            onNameChange = {},
            onQtyChange = {},
            onUnitChange = {},
            onPriceChange = {},
            onOpenExpiryPicker = {},
            onClearExpiry = {},
            onCancel = {},
            onSave = {},
        )
    }
}

@Preview(name = "Quick Edit Sheet · No Expiry", showBackground = true, widthDp = 390)
@Composable
private fun ReceiptItemQuickEditSheetEmptyExpiryPreview() {
    FridgeWiseTheme {
        ReceiptItemQuickEditSheetContent(
            name = "Phi lê ức gà tươi",
            qtyText = "1.5",
            unit = "kg",
            priceText = "125000",
            expiryDate = null,
            isSaving = false,
            errorMessage = null,
            onNameChange = {},
            onQtyChange = {},
            onUnitChange = {},
            onPriceChange = {},
            onOpenExpiryPicker = {},
            onClearExpiry = {},
            onCancel = {},
            onSave = {},
        )
    }
}
