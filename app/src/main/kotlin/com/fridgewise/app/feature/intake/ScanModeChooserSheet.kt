package com.fridgewise.app.feature.intake

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.feature.recipe.pressScaleAnimation
import com.fridgewise.app.ui.components.FridgeWiseCard
import com.fridgewise.app.ui.components.fridgeWiseCardColors
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanModeChooserSheet(
    onDismiss: () -> Unit,
    onSelectMode: (fridgeId: String, fridgeName: String, sourceType: ScanSourceType) -> Unit,
    onManageFridges: () -> Unit,
    viewModel: ScanEntryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        viewModel.refreshWorkspace()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ScanChooserColors.SheetGradientTop,
        contentColor = ScanChooserColors.TitleInk,
        scrimColor = ScanChooserColors.Scrim,
        shape = ScanChooserShapes.SheetContainer,
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = {
            Box(
                modifier =
                    Modifier
                        .padding(
                            top = ScanChooserDimens.DragHandleTopPadding,
                            bottom = ScanChooserDimens.DragHandleBottomPadding,
                        ).size(
                            width = ScanChooserDimens.DragHandleWidth,
                            height = ScanChooserDimens.DragHandleHeight,
                        ).clip(ScanChooserShapes.DragHandle)
                        .background(ScanChooserColors.DragHandle),
            )
        },
    ) {
        ScanModeChooserContent(
            state = state,
            onSelectMode = onSelectMode,
            onManageFridges = onManageFridges,
            onRetry = { viewModel.refreshWorkspace(forceLoading = true) },
            onSwitchFridge = viewModel::switchFridge,
        )
    }
}

@Composable
fun ScanModeChooserContent(
    state: ScanEntryUiState,
    onSelectMode: (fridgeId: String, fridgeName: String, sourceType: ScanSourceType) -> Unit,
    onManageFridges: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onSwitchFridge: (String) -> Unit = {},
    selectionFeedbackDelayMillis: Long = ScanChooserMotion.SELECTION_FEEDBACK_DELAY_MILLIS,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                ScanChooserColors.SheetGradientTop,
                                ScanChooserColors.SheetGradientBottom,
                            ),
                    ),
                ).navigationBarsPadding()
                .padding(horizontal = ScanChooserDimens.SheetHorizontalPadding)
                .padding(bottom = ScanChooserDimens.SheetBottomPadding),
    ) {
        Text(
            text = stringResource(R.string.scan_chooser_title),
            style = ScanChooserTypography.SheetTitle,
            color = ScanChooserColors.TitleInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(ScanChooserDimens.TitleToPillsGap))

        AnimatedContent(
            targetState = state,
            contentKey = { target ->
                when (target) {
                    ScanEntryUiState.Loading -> 0
                    ScanEntryUiState.NoFridge -> 1
                    is ScanEntryUiState.ViewerOnly -> 2
                    is ScanEntryUiState.Error -> 3
                    is ScanEntryUiState.Ready -> 4
                }
            },
            transitionSpec = {
                fadeIn(
                    animationSpec =
                        tween(
                            durationMillis = ScanChooserMotion.CONTENT_FADE_MILLIS,
                            easing = ScanChooserMotion.StandardEasing,
                        ),
                ) togetherWith
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis = ScanChooserMotion.CONTENT_FADE_MILLIS,
                                easing = ScanChooserMotion.StandardEasing,
                            ),
                    )
            },
            label = "ScanChooserContentState",
        ) { currentState ->
            when (currentState) {
                ScanEntryUiState.Loading -> {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = QuickEditSheetColors.PrimaryCta,
                        )
                        Text(
                            text = stringResource(R.string.scan_chooser_loading_workspace),
                            style = ScanChooserTypography.OptionDescription,
                            color = ScanChooserColors.SubtitleInk,
                        )
                    }
                }

                ScanEntryUiState.NoFridge -> {
                    BlockedChooserCard(
                        title = stringResource(R.string.scan_chooser_no_fridge_title),
                        message = stringResource(R.string.scan_chooser_no_fridge_message),
                        actionLabel = stringResource(R.string.scan_chooser_open_fridges),
                        onAction = onManageFridges,
                        isError = false,
                    )
                }

                is ScanEntryUiState.ViewerOnly -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        FridgePillSelector(
                            fridges = currentState.fridges,
                            activeFridge = currentState.fridge,
                            onSelectFridge = onSwitchFridge,
                            onManageFridges = onManageFridges,
                        )
                        Spacer(Modifier.height(ScanChooserDimens.SectionGap))
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = ScanChooserColors.SectionDivider,
                        )
                        Spacer(Modifier.height(ScanChooserDimens.SectionGap))
                        BlockedChooserCard(
                            title = stringResource(R.string.scan_chooser_viewer_title),
                            message = stringResource(R.string.scan_chooser_viewer_message, currentState.fridge.name),
                            actionLabel = stringResource(R.string.scan_chooser_switch_fridge),
                            onAction = onManageFridges,
                            isError = false,
                        )
                    }
                }

                is ScanEntryUiState.Error -> {
                    BlockedChooserCard(
                        title = stringResource(R.string.state_error_title),
                        message = currentState.message,
                        actionLabel = stringResource(R.string.state_retry),
                        onAction = onRetry,
                        isError = true,
                    )
                }

                is ScanEntryUiState.Ready -> {
                    var pendingMode by remember(currentState.fridge.id) { mutableStateOf<ScanSourceType?>(null) }

                    LaunchedEffect(pendingMode, currentState.fridge.id) {
                        val mode = pendingMode ?: return@LaunchedEffect
                        delay(selectionFeedbackDelayMillis)
                        onSelectMode(currentState.fridge.id, currentState.fridge.name, mode)
                        pendingMode = null
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ScanChooserDimens.OptionRowGap),
                    ) {
                        ScanOptionRow(
                            title = stringResource(R.string.scan_option_receipt_title),
                            description = stringResource(R.string.scan_option_receipt_desc_short),
                            iconRes = R.drawable.ic_scan_receipt,
                            iconCircleBg = ScanChooserColors.ReceiptIconCircleBg,
                            iconCircleSelectedBg = ScanChooserColors.ReceiptIconCircleSelectedBg,
                            iconTint = ScanChooserColors.ReceiptIconTint,
                            isSelected = pendingMode == ScanSourceType.RECEIPT,
                            onClick = {
                                if (pendingMode == null) {
                                    pendingMode = ScanSourceType.RECEIPT
                                }
                            },
                            modifier = Modifier.testTag("scanModeReceipt"),
                        )
                        ScanOptionRow(
                            title = stringResource(R.string.scan_option_label_title),
                            description = stringResource(R.string.scan_option_label_desc_short),
                            iconRes = R.drawable.ic_scan_label,
                            iconCircleBg = ScanChooserColors.LabelIconCircleBg,
                            iconCircleSelectedBg = ScanChooserColors.LabelIconCircleSelectedBg,
                            iconTint = ScanChooserColors.LabelIconTint,
                            isSelected = pendingMode == ScanSourceType.PRODUCT_LABEL,
                            onClick = {
                                if (pendingMode == null) {
                                    pendingMode = ScanSourceType.PRODUCT_LABEL
                                }
                            },
                            modifier = Modifier.testTag("scanModeLabel"),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FridgePillSelector(
    fridges: List<Fridge>,
    activeFridge: Fridge,
    onSelectFridge: (String) -> Unit,
    onManageFridges: () -> Unit,
) {
    val groupCd = stringResource(R.string.scan_chooser_fridge_group_cd)
    val selectedStateCd = stringResource(R.string.scan_chooser_selected_state)
    val unselectedStateCd = stringResource(R.string.scan_chooser_unselected_state)

    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics { contentDescription = groupCd },
        horizontalArrangement = Arrangement.spacedBy(ScanChooserDimens.PillHorizontalGap, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(ScanChooserDimens.PillVerticalGap),
    ) {
        fridges.forEach { fridge ->
            val isSelected = fridge.id == activeFridge.id
            val interactionSource = remember(fridge.id) { MutableInteractionSource() }
            val bgColor by animateColorAsState(
                targetValue =
                    if (isSelected) {
                        ScanChooserColors.PillSelectedBg
                    } else {
                        ScanChooserColors.PillUnselectedBg
                    },
                animationSpec =
                    tween(
                        durationMillis = ScanChooserMotion.COLOR_TRANSITION_MILLIS,
                        easing = ScanChooserMotion.StandardEasing,
                    ),
                label = "PillBg_${fridge.id}",
            )
            val fgColor by animateColorAsState(
                targetValue =
                    if (isSelected) {
                        ScanChooserColors.PillSelectedFg
                    } else {
                        ScanChooserColors.PillUnselectedFg
                    },
                animationSpec =
                    tween(
                        durationMillis = ScanChooserMotion.COLOR_TRANSITION_MILLIS,
                        easing = ScanChooserMotion.StandardEasing,
                    ),
                label = "PillFg_${fridge.id}",
            )

            Surface(
                onClick = { onSelectFridge(fridge.id) },
                interactionSource = interactionSource,
                shape = ScanChooserShapes.FridgePill,
                color = bgColor,
                border =
                    if (isSelected) {
                        null
                    } else {
                        BorderStroke(ScanChooserDimens.PillBorderWidth, ScanChooserColors.PillUnselectedBorder)
                    },
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = ScanChooserDimens.PillMinHeight)
                        .pressScaleAnimation(
                            interactionSource = interactionSource,
                            pressedScale = ScanChooserMotion.PILL_PRESS_SCALE,
                        ).semantics {
                            selected = isSelected
                            stateDescription = if (isSelected) selectedStateCd else unselectedStateCd
                        }.testTag("scanFridgePill_${fridge.id}"),
            ) {
                Row(
                    modifier =
                        Modifier.padding(
                            horizontal = ScanChooserDimens.PillHorizontalPadding,
                            vertical = ScanChooserDimens.PillVerticalPadding,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ScanChooserDimens.PillIconGap),
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(R.drawable.ic_fridge_kitchen),
                            contentDescription = null,
                            tint = fgColor,
                            modifier = Modifier.size(ScanChooserDimens.PillIconSize),
                        )
                    }
                    Text(
                        text = fridge.name,
                        style = ScanChooserTypography.PillLabel,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val manageInteractionSource = remember { MutableInteractionSource() }
        Surface(
            onClick = onManageFridges,
            interactionSource = manageInteractionSource,
            shape = ScanChooserShapes.FridgePill,
            color = ScanChooserColors.PillManageBg,
            border = BorderStroke(ScanChooserDimens.PillBorderWidth, ScanChooserColors.PillManageBorder),
            modifier =
                Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = ScanChooserDimens.PillMinHeight)
                    .pressScaleAnimation(
                        interactionSource = manageInteractionSource,
                        pressedScale = ScanChooserMotion.PILL_PRESS_SCALE,
                    ).testTag("scanManageFridgesPill"),
        ) {
            Row(
                modifier =
                    Modifier.padding(
                        horizontal = ScanChooserDimens.PillHorizontalPadding,
                        vertical = ScanChooserDimens.PillVerticalPadding,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.scan_chooser_switch_fridge),
                    style = ScanChooserTypography.PillLabel,
                    color = ScanChooserColors.PillManageFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ScanOptionRow(
    title: String,
    description: String,
    @DrawableRes iconRes: Int,
    iconCircleBg: Color,
    iconCircleSelectedBg: Color,
    iconTint: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rowBgColor by animateColorAsState(
        targetValue =
            if (isSelected) {
                ScanChooserColors.OptionRowSelectedBg
            } else {
                ScanChooserColors.OptionRowUnselectedBg
            },
        animationSpec =
            tween(
                durationMillis = ScanChooserMotion.COLOR_TRANSITION_MILLIS,
                easing = ScanChooserMotion.StandardEasing,
            ),
        label = "OptionRowBg",
    )
    val rowBorderColor by animateColorAsState(
        targetValue =
            if (isSelected) {
                ScanChooserColors.OptionRowSelectedBorder
            } else {
                ScanChooserColors.OptionGroupBorder
            },
        animationSpec =
            tween(
                durationMillis = ScanChooserMotion.COLOR_TRANSITION_MILLIS,
                easing = ScanChooserMotion.StandardEasing,
            ),
        label = "OptionRowBorder",
    )
    val animatedIconCircleBg by animateColorAsState(
        targetValue =
            if (isSelected) {
                iconCircleSelectedBg
            } else {
                iconCircleBg
            },
        animationSpec =
            tween(
                durationMillis = ScanChooserMotion.COLOR_TRANSITION_MILLIS,
                easing = ScanChooserMotion.StandardEasing,
            ),
        label = "OptionIconBg",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ScanChooserShapes.OptionRow,
        color = rowBgColor,
        border = BorderStroke(1.dp, rowBorderColor),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ScanChooserDimens.OptionRowMinHeight)
                .pressScaleAnimation(
                    interactionSource = interactionSource,
                    pressedScale = ScanChooserMotion.OPTION_ROW_PRESS_SCALE,
                ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ScanChooserDimens.OptionRowHorizontalPadding,
                        vertical = ScanChooserDimens.OptionRowVerticalPadding,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ScanChooserDimens.OptionIconToTextGap),
        ) {
            Box(modifier = Modifier.size(ScanChooserDimens.OptionIconBoxSize)) {
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .clip(ScanChooserShapes.OptionIconContainer)
                            .background(animatedIconCircleBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(ScanChooserDimens.OptionIconSize),
                    )
                }

                OptionCheckBadge(
                    visible = isSelected,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = ScanChooserTypography.OptionTitle,
                    color = ScanChooserColors.TitleInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(ScanChooserDimens.OptionTitleToDescGap))
                Text(
                    text = description,
                    style = ScanChooserTypography.OptionDescription,
                    color = ScanChooserColors.SubtitleInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_scan_chevron_right),
                contentDescription = null,
                tint = ScanChooserColors.ChevronTint,
                modifier = Modifier.size(ScanChooserDimens.OptionTrailingChevronSize),
            )
        }
    }
}

@Composable
private fun OptionCheckBadge(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter =
            scaleIn(
                animationSpec =
                    spring(
                        dampingRatio = ScanChooserMotion.BADGE_POP_DAMPING,
                        stiffness = ScanChooserMotion.BADGE_POP_STIFFNESS,
                    ),
            ) + fadeIn(),
        modifier = modifier,
    ) {
        Box(
            modifier =
                Modifier
                    .size(ScanChooserDimens.OptionCheckBadgeSize)
                    .clip(CircleShape)
                    .background(ScanChooserColors.OptionBadgeBg)
                    .border(
                        width = ScanChooserDimens.OptionCheckBadgeBorder,
                        color = ScanChooserColors.OptionBadgeBorder,
                        shape = CircleShape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_fridge_check),
                contentDescription = null,
                tint = ScanChooserColors.OptionBadgeFg,
                modifier = Modifier.size(ScanChooserDimens.OptionCheckIconSize),
            )
        }
    }
}

@Composable
private fun BlockedChooserCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    isError: Boolean,
) {
    val containerColor =
        if (isError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        } else {
            ScanChooserColors.WarningBg
        }
    val borderColor =
        if (isError) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        } else {
            ScanChooserColors.WarningBorder
        }
    val titleColor =
        if (isError) {
            MaterialTheme.colorScheme.error
        } else {
            ScanChooserColors.WarningTitle
        }

    FridgeWiseCard(
        shape = ScanChooserShapes.OptionGroup,
        colors = fridgeWiseCardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ScanChooserColors.SubtitleInk,
            )
            Spacer(Modifier.height(2.dp))
            if (isError) {
                Button(
                    onClick = onAction,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(actionLabel)
                }
            } else {
                OutlinedButton(
                    onClick = onAction,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Preview(name = "ModeChooser Ready · Light", showBackground = true)
@Composable
private fun ScanModeChooserReadyPreview() {
    val fridges =
        listOf(
            Fridge("f1", "Tủ phòng trọ", FridgeRole.OWNER),
            Fridge("f2", "Tủ bếp chính", FridgeRole.EDITOR),
            Fridge("f3", "Tủ gia đình", FridgeRole.VIEWER),
        )
    FridgeWiseTheme {
        ScanModeChooserContent(
            state = ScanEntryUiState.Ready(fridge = fridges[0], fridges = fridges),
            onSelectMode = { _, _, _ -> },
            onManageFridges = {},
            onRetry = {},
        )
    }
}

@Preview(name = "ModeChooser Viewer · Light", showBackground = true)
@Composable
private fun ScanModeChooserViewerPreview() {
    val fridges =
        listOf(
            Fridge("f1", "Tủ phòng trọ", FridgeRole.OWNER),
            Fridge("f2", "Tủ bếp chính", FridgeRole.EDITOR),
            Fridge("f3", "Tủ gia đình", FridgeRole.VIEWER),
        )
    FridgeWiseTheme {
        ScanModeChooserContent(
            state = ScanEntryUiState.ViewerOnly(fridge = fridges[2], fridges = fridges),
            onSelectMode = { _, _, _ -> },
            onManageFridges = {},
            onRetry = {},
        )
    }
}
