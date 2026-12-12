package com.fridgewise.app.feature.fridge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.usecase.JoinFridgeByInviteCodeUseCase
import com.fridgewise.app.domain.usecase.ValidateFridgeNameUseCase
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val VIETNAMESE_LOCALE: Locale = Locale.forLanguageTag("vi-VN")

private enum class FridgeFilter {
    ALL,
    MINE,
    SHARED,
}

private data class FridgePreset(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
)

private val FRIDGE_PRESETS =
    listOf(
        FridgePreset(R.string.fridge_preset_kitchen, R.drawable.ic_fridge_kitchen),
        FridgePreset(R.string.fridge_preset_dorm, R.drawable.ic_fridge_dorm),
        FridgePreset(R.string.fridge_preset_grandma, R.drawable.ic_fridge_shared),
    )

@Composable
fun FridgeManagementRoute(
    onBack: (() -> Unit)? = null,
    viewModel: FridgeManagementViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is FridgeUiEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
            }
        }
    }

    FridgeManagementScreen(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = { viewModel.refresh(fromPullToRefresh = true) },
        onRetry = { viewModel.refresh(fromPullToRefresh = false) },
        onCreateClick = viewModel::openCreateSheet,
        onOpenJoinSheet = viewModel::openJoinSheet,
        onSelectFridge = viewModel::selectFridge,
        onDetailsClick = viewModel::openDetailsSheet,
        onInviteCodeChange = viewModel::onInviteCodeChange,
        onJoinByCodeSubmit = viewModel::submitJoinByCode,
        onSheetNameChange = viewModel::onSheetNameChange,
        onSheetDismiss = viewModel::dismissSheet,
        onSheetSubmit = viewModel::submitSheet,
        onInviteRetry = viewModel::retryInvite,
        onInviteRotateRequest = viewModel::requestRotateInvite,
        onInviteRotateConfirm = viewModel::confirmRotateInvite,
        onInviteRotateDismiss = viewModel::dismissRotateConfirm,
        onInviteCopied = viewModel::notifyInviteCopied,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FridgeManagementScreen(
    state: FridgeManagementUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: (() -> Unit)? = null,
    onRefresh: () -> Unit,
    onRetry: () -> Unit = onRefresh,
    onCreateClick: () -> Unit,
    onOpenJoinSheet: () -> Unit = {},
    onSelectFridge: (String) -> Unit,
    onDetailsClick: (Fridge) -> Unit,
    onInviteCodeChange: (String) -> Unit = {},
    onJoinByCodeSubmit: () -> Unit = {},
    onSheetNameChange: (String) -> Unit,
    onSheetDismiss: () -> Unit,
    onSheetSubmit: () -> Unit,
    onInviteRetry: () -> Unit = {},
    onInviteRotateRequest: () -> Unit = {},
    onInviteRotateConfirm: () -> Unit = {},
    onInviteRotateDismiss: () -> Unit = {},
    onInviteCopied: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val isContentState = state is FridgeManagementUiState.Content
    val isScrolled by remember(isContentState) {
        derivedStateOf {
            isContentState &&
                (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12)
        }
    }
    val topBarBg by animateColorAsState(
        targetValue = if (isScrolled) FridgeUiTokens.TopBarScrolledBg else Color.Transparent,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "TopBarBg",
    )
    val topBarDividerColor by animateColorAsState(
        targetValue = if (isScrolled) FridgeUiTokens.CardOutline.copy(alpha = 0.85f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "TopBarDivider",
    )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val gradientHeightPx = 220.dp.toPx()
                    val baseGradient =
                        Brush.verticalGradient(
                            colorStops =
                                arrayOf(
                                    0f to FridgeUiTokens.CanvasTop,
                                    1f to FridgeUiTokens.CanvasBottom,
                                ),
                            startY = 0f,
                            endY = gradientHeightPx,
                        )
                    onDrawBehind {
                        drawRect(color = FridgeUiTokens.CanvasBottom)
                        drawRect(brush = baseGradient, size = Size(size.width, gradientHeightPx))
                    }
                },
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding().imePadding(),
                )
            },
            topBar = {
                val fridgeCount =
                    (state as? FridgeManagementUiState.Content)?.fridges?.size
                Surface(color = topBarBg) {
                    Column {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(
                                        start = 12.dp,
                                        end = 20.dp,
                                        top = 10.dp,
                                        bottom = 12.dp,
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (onBack != null) {
                                CircularIconButton(
                                    onClick = onBack,
                                    contentDescription = stringResource(R.string.fridge_action_back),
                                    visualSize = 44.dp,
                                    modifier = Modifier.testTag("fwFridgesBack"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = FridgeUiTokens.InkPrimary,
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.fridge_screen_title),
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 20.sp,
                                    color = FridgeUiTokens.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (fridgeCount != null) {
                                    Text(
                                        text = stringResource(R.string.fridge_count_subtitle, fridgeCount),
                                        fontFamily = BodyFontFamily,
                                        fontSize = 13.sp,
                                        color = FridgeUiTokens.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = topBarDividerColor,
                        )
                    }
                }
            },
        ) { innerPadding ->
            val topPadding = innerPadding.calculateTopPadding()
            when (state) {
                FridgeManagementUiState.Loading -> {
                    FridgeLoadingSkeleton(topPadding = topPadding)
                }

                is FridgeManagementUiState.Empty -> {
                    val pullRefreshState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = onRefresh,
                        state = pullRefreshState,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullRefreshState,
                                isRefreshing = state.isRefreshing,
                                containerColor = FridgeUiTokens.CardSurface,
                                color = FridgeUiTokens.EmeraldDeep,
                                modifier =
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = topPadding),
                            )
                        },
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(top = topPadding)
                                    .navigationBarsPadding()
                                    .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center,
                        ) {
                            FridgeEmptyState(
                                onCreateClick = onCreateClick,
                                onJoinClick = onOpenJoinSheet,
                            )
                        }
                    }
                    state.dialog?.let { sheet ->
                        FridgeFormBottomSheet(
                            sheet = sheet,
                            isSubmitting = state.isSubmitting,
                            onInputChange = onSheetNameChange,
                            onDismiss = onSheetDismiss,
                            onConfirm = onSheetSubmit,
                        )
                    }
                }

                is FridgeManagementUiState.Content -> {
                    val pullRefreshState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = onRefresh,
                        state = pullRefreshState,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullRefreshState,
                                isRefreshing = state.isRefreshing,
                                containerColor = FridgeUiTokens.CardSurface,
                                color = FridgeUiTokens.EmeraldDeep,
                                modifier =
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = topPadding),
                            )
                        },
                    ) {
                        FridgeContentList(
                            state = state,
                            listState = listState,
                            topPadding = topPadding,
                            onCreateClick = onCreateClick,
                            onOpenJoinSheet = onOpenJoinSheet,
                            onSelectFridge = onSelectFridge,
                            onDetailsClick = onDetailsClick,
                            onInviteCodeChange = onInviteCodeChange,
                            onJoinByCodeSubmit = onJoinByCodeSubmit,
                        )
                    }
                    state.dialog?.let { sheet ->
                        FridgeFormBottomSheet(
                            sheet = sheet,
                            isSubmitting = state.isSubmitting,
                            onInputChange = onSheetNameChange,
                            onDismiss = onSheetDismiss,
                            onConfirm = onSheetSubmit,
                            onInviteRetry = onInviteRetry,
                            onInviteRotateRequest = onInviteRotateRequest,
                            onInviteRotateConfirm = onInviteRotateConfirm,
                            onInviteRotateDismiss = onInviteRotateDismiss,
                            onInviteCopied = onInviteCopied,
                        )
                    }
                }

                is FridgeManagementUiState.Error -> {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(top = topPadding)
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center,
                    ) {
                        FridgeErrorState(
                            message = state.message,
                            onRetry = onRetry,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CircularIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visualSize: Dp = 40.dp,
    icon: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .semantics { this.contentDescription = contentDescription },
    ) {
        Surface(
            shape = CircleShape,
            color = FridgeUiTokens.CardSurface,
            border = BorderStroke(1.dp, FridgeUiTokens.CardOutline),
            shadowElevation = 2.dp,
            modifier = Modifier.size(visualSize),
        ) {
            Box(contentAlignment = Alignment.Center) {
                icon()
            }
        }
    }
}

@Composable
private fun FridgeContentList(
    state: FridgeManagementUiState.Content,
    listState: LazyListState,
    topPadding: Dp,
    onCreateClick: () -> Unit,
    onOpenJoinSheet: () -> Unit,
    onSelectFridge: (String) -> Unit,
    onDetailsClick: (Fridge) -> Unit,
    onInviteCodeChange: (String) -> Unit,
    onJoinByCodeSubmit: () -> Unit,
) {
    var selectedFilter by rememberSaveable { mutableStateOf(FridgeFilter.ALL) }
    val ownerCount = remember(state.fridges) { state.fridges.count { it.role == FridgeRole.OWNER } }
    val sharedCount = state.fridges.size - ownerCount
    val filteredFridges =
        remember(state.fridges, selectedFilter) {
            when (selectedFilter) {
                FridgeFilter.ALL -> state.fridges
                FridgeFilter.MINE -> state.fridges.filter { it.role == FridgeRole.OWNER }
                FridgeFilter.SHARED -> state.fridges.filter { it.role != FridgeRole.OWNER }
            }
        }

    val isInspection = LocalInspectionMode.current
    val entranceProgress = remember(isInspection) { Animatable(if (isInspection) 1f else 0f) }
    LaunchedEffect(isInspection) {
        if (!isInspection && entranceProgress.value < 1f) {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            )
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding =
            PaddingValues(
                start = 20.dp,
                top = topPadding + 10.dp,
                end = 20.dp,
                bottom = navBarBottom + 28.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "filter_chips", contentType = "filter_chips") {
            Box(modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)) {
                FridgeFilterChips(
                    selected = selectedFilter,
                    totalCount = state.fridges.size,
                    ownerCount = ownerCount,
                    sharedCount = sharedCount,
                    onSelectFilter = { selectedFilter = it },
                )
            }
        }

        if (selectedFilter == FridgeFilter.SHARED) {
            item(key = "join_by_code_card", contentType = "join_by_code") {
                JoinByInviteCodeCard(
                    codeInput = state.inviteCodeInput,
                    errorMessage = state.inviteErrorMessage,
                    isJoining = state.isJoiningByCode,
                    isBusy = state.isBusy,
                    onCodeChange = onInviteCodeChange,
                    onSubmit = onJoinByCodeSubmit,
                    modifier = Modifier.animateItem(),
                )
            }
        }

        itemsIndexed(
            items = filteredFridges,
            key = { _, fridge -> fridge.id },
            contentType = { _, _ -> "workspace_card" },
        ) { index, fridge ->
            val clampedIndex = minOf(index, 5)
            WorkspaceFridgeCard(
                fridge = fridge,
                isActive = fridge.id == state.activeFridgeId,
                enabled = !state.isBusy,
                onSelect = { onSelectFridge(fridge.id) },
                onDetails = { onDetailsClick(fridge) },
                modifier =
                    Modifier
                        .animateItem()
                        .graphicsLayer {
                            val start = 0.10f + clampedIndex * 0.08f
                            val p = ((entranceProgress.value - start) / 0.6f).coerceIn(0f, 1f)
                            alpha = p
                            translationY = (1f - p) * 14.dp.toPx()
                        },
            )
        }

        if (selectedFilter == FridgeFilter.MINE && filteredFridges.isEmpty()) {
            item(key = "mine_empty_hint", contentType = "empty_hint") {
                Text(
                    text = stringResource(R.string.fridge_mine_empty_hint),
                    fontFamily = BodyFontFamily,
                    fontSize = 13.5.sp,
                    color = FridgeUiTokens.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }

        if (selectedFilter == FridgeFilter.SHARED && filteredFridges.isEmpty()) {
            item(key = "shared_empty_hint", contentType = "empty_hint") {
                Text(
                    text = stringResource(R.string.fridge_shared_empty_hint),
                    fontFamily = BodyFontFamily,
                    fontSize = 13.sp,
                    color = FridgeUiTokens.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }

        if (selectedFilter != FridgeFilter.SHARED) {
            item(key = "fridge_action_tiles", contentType = "action_tiles") {
                FridgeActionTilesRow(
                    enabled = !state.isBusy,
                    onCreateClick = onCreateClick,
                    onJoinClick = onOpenJoinSheet,
                    modifier = Modifier.padding(top = 4.dp).animateItem(),
                )
            }
        }
    }
}

@Composable
private fun FridgeFilterChips(
    selected: FridgeFilter,
    totalCount: Int,
    ownerCount: Int,
    sharedCount: Int,
    onSelectFilter: (FridgeFilter) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FridgeFilterChip(
            label = stringResource(R.string.fridge_filter_all),
            count = totalCount,
            isSelected = selected == FridgeFilter.ALL,
            onClick = { onSelectFilter(FridgeFilter.ALL) },
            modifier = Modifier.testTag("fwFilterAll"),
        )
        FridgeFilterChip(
            label = stringResource(R.string.fridge_filter_mine),
            count = ownerCount,
            isSelected = selected == FridgeFilter.MINE,
            onClick = { onSelectFilter(FridgeFilter.MINE) },
            modifier = Modifier.testTag("fwFilterMine"),
        )
        FridgeFilterChip(
            label = stringResource(R.string.fridge_filter_shared),
            count = sharedCount,
            isSelected = selected == FridgeFilter.SHARED,
            onClick = { onSelectFilter(FridgeFilter.SHARED) },
            modifier = Modifier.testTag("fwFilterShared"),
        )
    }
}

@Composable
private fun FridgeFilterChip(
    label: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) FridgeUiTokens.Emerald else FridgeUiTokens.CardSurface,
        animationSpec = tween(durationMillis = 180),
        label = "ChipContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else FridgeUiTokens.InkSecondary,
        animationSpec = tween(durationMillis = 180),
        label = "ChipContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) FridgeUiTokens.Emerald else FridgeUiTokens.CardOutline,
        animationSpec = tween(durationMillis = 180),
        label = "ChipBorder",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        interactionSource = interactionSource,
        modifier =
            modifier
                .heightIn(min = 36.dp)
                .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                fontFamily = BodyFontFamily,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = count.toString(),
                fontFamily = BodyFontFamily,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 13.sp,
                color =
                    if (isSelected) {
                        Color.White.copy(alpha = 0.85f)
                    } else {
                        FridgeUiTokens.InkMuted
                    },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun WorkspaceFridgeCard(
    fridge: Fridge,
    isActive: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState =
        animateFloatAsState(
            targetValue = if (isPressed) 0.985f else 1f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
            label = "CardPressScale",
        )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) FridgeUiTokens.EmeraldBorder else FridgeUiTokens.CardOutline,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "CardBorder",
    )
    val checkScaleState =
        animateFloatAsState(
            targetValue = if (isActive) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
            label = "CardCheckScale",
        )
    val cardShape = RoundedCornerShape(16.dp)
    val controlBoxShape = RoundedCornerShape(14.dp)
    val detailsDesc = "${stringResource(R.string.fridge_action_details)} ${fridge.name}"
    val activeStateDesc = stringResource(R.string.fridge_active_cd)
    val selectDesc = stringResource(R.string.fridge_action_select_cd, fridge.name)
    val roleLabel = stringResource(roleLabelRes(fridge.role))

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (isActive) Modifier.testTag("fwActiveHeroCard") else Modifier)
                .graphicsLayer {
                    val scale = pressScaleState.value
                    scaleX = scale
                    scaleY = scale
                }.shadow(
                    elevation = if (isActive) 6.dp else 3.dp,
                    shape = cardShape,
                    ambientColor = FridgeUiTokens.CardShadow.copy(alpha = 0.10f),
                    spotColor = FridgeUiTokens.CardShadow.copy(alpha = 0.12f),
                ).clip(cardShape)
                .background(
                    if (isActive) FridgeUiTokens.MintTileBg else FridgeUiTokens.CardSurface,
                ).border(
                    width = if (isActive) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = cardShape,
                ).clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        if (!isActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect()
                        }
                    },
                ).semantics {
                    selected = isActive
                }.padding(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.illu_fridge_emerald),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier
                            .height(76.dp)
                            .graphicsLayer { alpha = if (isActive) 1f else 0.72f },
                )
                Spacer(modifier = Modifier.weight(1f))
                Column(
                    modifier =
                        Modifier
                            .width(52.dp)
                            .clip(controlBoxShape)
                            .border(1.dp, FridgeUiTokens.CardOutline, controlBoxShape),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clickable(enabled = enabled, onClick = onDetails)
                                .semantics { contentDescription = detailsDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_fridge_sliders),
                            contentDescription = null,
                            tint =
                                if (isActive) FridgeUiTokens.EmeraldDeep else FridgeUiTokens.InkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = FridgeUiTokens.CardOutline)
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .background(
                                    if (isActive) FridgeUiTokens.MintSurface else Color.Transparent,
                                ).clickable(enabled = enabled) {
                                    if (!isActive) onSelect()
                                }.semantics {
                                    contentDescription =
                                        if (isActive) activeStateDesc else selectDesc
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.5.dp,
                                        color =
                                            if (isActive) {
                                                FridgeUiTokens.Emerald
                                            } else {
                                                FridgeUiTokens.DragHandle
                                            },
                                        shape = CircleShape,
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val scale = checkScaleState.value
                                            scaleX = scale
                                            scaleY = scale
                                            alpha = if (scale > 0.01f) 1f else 0f
                                        }.clip(CircleShape)
                                        .background(FridgeUiTokens.Emerald),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_fridge_check),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = fridge.name,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                color = FridgeUiTokens.InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isActive) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(FridgeUiTokens.Emerald),
                    )
                    Text(
                        text = stringResource(R.string.fridge_status_active),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = FridgeUiTokens.EmeraldDeep,
                        maxLines = 1,
                    )
                    Text(
                        text = "·",
                        fontFamily = BodyFontFamily,
                        fontSize = 13.sp,
                        color = FridgeUiTokens.InkMuted,
                        maxLines = 1,
                    )
                }
                Icon(
                    painter = painterResource(roleIconRes(fridge.role)),
                    contentDescription = null,
                    tint = if (isActive) FridgeUiTokens.EmeraldDeep else FridgeUiTokens.InkMuted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = roleLabel,
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = if (isActive) FridgeUiTokens.EmeraldDeep else FridgeUiTokens.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FridgeActionTilesRow(
    enabled: Boolean,
    onCreateClick: () -> Unit,
    onJoinClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FridgeDashedActionTile(
            label = stringResource(R.string.fridge_action_create),
            enabled = enabled,
            onClick = onCreateClick,
            modifier = Modifier.weight(1f).testTag("fwCreateFridgeAction"),
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = FridgeUiTokens.EmeraldDeep,
                modifier = Modifier.size(16.dp),
            )
        }
        FridgeDashedActionTile(
            label = stringResource(R.string.fridge_action_join_code_tile),
            enabled = enabled,
            onClick = onJoinClick,
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_fridge_invite),
                contentDescription = null,
                tint = FridgeUiTokens.EmeraldDeep,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun FridgeDashedActionTile(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState =
        animateFloatAsState(
            targetValue = if (isPressed) 0.97f else 1f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
            label = "ActionTileScale",
        )
    val tileShape = RoundedCornerShape(16.dp)

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = tileShape,
        color = FridgeUiTokens.MintTileBg,
        modifier =
            modifier
                .heightIn(min = 64.dp)
                .graphicsLayer {
                    val scale = pressScaleState.value
                    scaleX = scale
                    scaleY = scale
                }.drawWithCache {
                    val strokeWidthPx = 1.4.dp.toPx()
                    val cornerRadiusPx = 16.dp.toPx()
                    val stroke =
                        Stroke(
                            width = strokeWidthPx,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                        )
                    val borderColor = FridgeUiTokens.Emerald.copy(alpha = 0.45f)
                    onDrawWithContent {
                        drawContent()
                        val inset = strokeWidthPx / 2f
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(inset, inset),
                            size =
                                Size(
                                    width = (size.width - strokeWidthPx).coerceAtLeast(0f),
                                    height = (size.height - strokeWidthPx).coerceAtLeast(0f),
                                ),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            style = stroke,
                        )
                    }
                },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(FridgeUiTokens.MintSurface),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = FridgeUiTokens.ForestInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun JoinByInviteCodeCard(
    codeInput: String,
    errorMessage: String?,
    isJoining: Boolean,
    isBusy: Boolean,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(16.dp)
    val focusManager = LocalFocusManager.current
    val canSubmit = codeInput.length >= JoinFridgeByInviteCodeUseCase.MIN_LENGTH && !isBusy
    val iconGradient =
        remember {
            Brush.linearGradient(
                colors = listOf(FridgeUiTokens.HeroGradMid, FridgeUiTokens.HeroGradEnd),
            )
        }
    val handleSubmit = {
        focusManager.clearFocus()
        onSubmit()
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("fwJoinInviteCard")
                .shadow(
                    elevation = 3.dp,
                    shape = cardShape,
                    ambientColor = FridgeUiTokens.CardShadow.copy(alpha = 0.14f),
                    spotColor = FridgeUiTokens.CardShadow.copy(alpha = 0.18f),
                ).clip(cardShape)
                .drawWithCache {
                    val washBrush =
                        Brush.verticalGradient(
                            colorStops =
                                arrayOf(
                                    0f to FridgeUiTokens.ActiveCardStart,
                                    0.42f to FridgeUiTokens.CardSurface,
                                    1f to FridgeUiTokens.CardSurface,
                                ),
                        )
                    onDrawBehind { drawRect(brush = washBrush) }
                }.border(
                    width = 1.dp,
                    color = FridgeUiTokens.MintBorder.copy(alpha = 0.85f),
                    shape = cardShape,
                ).padding(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(brush = iconGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fridge_invite),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.fridge_join_card_title),
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = FridgeUiTokens.InkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.fridge_join_card_subtitle),
                        fontFamily = BodyFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = FridgeUiTokens.InkMuted,
                    )
                }
            }

            InviteCodeInputField(
                value = codeInput,
                errorMessage = errorMessage,
                enabled = !isBusy,
                onValueChange = onCodeChange,
                onSubmit = { if (canSubmit) handleSubmit() },
            )

            GradientPrimaryButton(
                text = stringResource(R.string.fridge_join_action_submit),
                enabled = canSubmit,
                isLoading = isJoining,
                onClick = handleSubmit,
                modifier = Modifier.fillMaxWidth().testTag("fwJoinByCodeButton"),
            )
        }
    }
}

@Composable
private fun InviteCodeInputField(
    value: String,
    errorMessage: String?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val context = LocalContext.current
    val codeLabel = stringResource(R.string.fridge_join_code_label)
    var isFocused by remember { mutableStateOf(false) }
    val hasError = errorMessage != null
    val borderColor by animateColorAsState(
        targetValue =
            when {
                hasError -> FridgeUiTokens.ErrorFg
                isFocused -> FridgeUiTokens.Emerald
                else -> FridgeUiTokens.CardOutline
            },
        animationSpec = tween(durationMillis = 180),
        label = "InviteCodeBorder",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = FridgeUiTokens.InputFill,
            border = BorderStroke(if (isFocused || hasError) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                isError = hasError,
                textStyle =
                    TextStyle(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        letterSpacing = 1.6.sp,
                        color = FridgeUiTokens.InkPrimary,
                    ),
                placeholder = {
                    Text(
                        text = stringResource(R.string.fridge_join_code_placeholder),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                        letterSpacing = 0.5.sp,
                        color = FridgeUiTokens.InkMuted.copy(alpha = 0.72f),
                    )
                },
                trailingIcon = {
                    if (value.isEmpty()) {
                        Surface(
                            onClick = {
                                val pasted = readClipboardText(context)
                                if (!pasted.isNullOrBlank()) {
                                    onValueChange(pasted)
                                }
                            },
                            enabled = enabled,
                            shape = RoundedCornerShape(10.dp),
                            color = FridgeUiTokens.MintSurface,
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_fridge_paste),
                                    contentDescription = null,
                                    tint = FridgeUiTokens.EmeraldDeep,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.fridge_join_action_paste),
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = FridgeUiTokens.EmeraldDeep,
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = { onValueChange("") },
                            enabled = enabled,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.fridge_join_action_clear),
                                tint = FridgeUiTokens.InkMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        errorBorderColor = Color.Transparent,
                        disabledBorderColor = Color.Transparent,
                        cursorColor = FridgeUiTokens.Emerald,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("fwInviteCodeInput")
                        .semantics { contentDescription = codeLabel }
                        .onFocusChanged { isFocused = it.isFocused },
            )
        }

        AnimatedVisibility(
            visible = errorMessage != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Text(
                text = errorMessage.orEmpty(),
                fontFamily = BodyFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = FridgeUiTokens.ErrorFg,
                modifier =
                    Modifier
                        .padding(horizontal = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun GradientPrimaryButton(
    text: String,
    enabled: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isClickable = enabled && !isLoading
    val showActiveStyle = enabled || isLoading
    val scaleState =
        animateFloatAsState(
            targetValue = if (isPressed && isClickable) 0.98f else 1f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
            label = "GradientBtnScale",
        )
    val buttonShape = RoundedCornerShape(14.dp)

    Box(
        modifier =
            modifier
                .height(48.dp)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }.then(
                    if (showActiveStyle) {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = buttonShape,
                            ambientColor = FridgeUiTokens.HeroShadow.copy(alpha = 0.28f),
                            spotColor = FridgeUiTokens.HeroShadow.copy(alpha = 0.36f),
                        )
                    } else {
                        Modifier
                    },
                ).clip(buttonShape)
                .drawWithCache {
                    if (showActiveStyle) {
                        val brush =
                            Brush.horizontalGradient(
                                colors = listOf(FridgeUiTokens.HeroGradMid, FridgeUiTokens.HeroGradEnd),
                            )
                        onDrawBehind { drawRect(brush = brush) }
                    } else {
                        onDrawBehind { drawRect(color = FridgeUiTokens.SegmentTrack) }
                    }
                }.clickable(
                    enabled = isClickable,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp).testTag("fwPrimaryBtnLoading"),
                strokeWidth = 2.dp,
                color = Color.White,
            )
        } else {
            Text(
                text = text,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = if (enabled) Color.White else FridgeUiTokens.InkMuted,
            )
        }
    }
}

@Composable
private fun FridgeEmptyState(
    onCreateClick: () -> Unit,
    onJoinClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val breathScaleProvider: () -> Float =
        if (isInspection) {
            ({ 1f })
        } else {
            val infinite = rememberInfiniteTransition(label = "EmptyIlluBreath")
            val scaleState =
                infinite.animateFloat(
                    initialValue = 0.97f,
                    targetValue = 1.02f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "EmptyIlluScale",
                )
            ({ scaleState.value })
        }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = FridgeUiTokens.CardSurface,
        border = BorderStroke(1.dp, FridgeUiTokens.CardOutline),
        shadowElevation = 4.dp,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.illu_fridge_emerald),
                contentDescription = stringResource(R.string.fridge_illustration_desc),
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            val scale = breathScaleProvider()
                            scaleX = scale
                            scaleY = scale
                        },
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.fridge_empty_title),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = FridgeUiTokens.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.fridge_empty_subtitle),
                fontFamily = BodyFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = FridgeUiTokens.InkSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            GradientPrimaryButton(
                text = stringResource(R.string.fridge_action_create_first),
                enabled = true,
                isLoading = false,
                onClick = onCreateClick,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onJoinClick,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FridgeUiTokens.MintBorder),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = FridgeUiTokens.ForestInk,
                        containerColor = FridgeUiTokens.MintTileBg,
                    ),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fridge_invite),
                    contentDescription = null,
                    tint = FridgeUiTokens.EmeraldDeep,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.fridge_action_join_by_code),
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                )
            }
        }
    }
}

@Composable
private fun FridgeLoadingSkeleton(
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val shimmerAlphaProvider: () -> Float =
        if (isInspection) {
            ({ 0.75f })
        } else {
            val infinite = rememberInfiniteTransition(label = "SkeletonShimmer")
            val alphaState =
                infinite.animateFloat(
                    initialValue = 0.48f,
                    targetValue = 0.92f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "SkeletonAlpha",
                )
            ({ alphaState.value })
        }
    val loadingDesc = stringResource(R.string.fridge_loading_desc)

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .testTag("fwFridgeLoading")
                .semantics { contentDescription = loadingDesc }
                .padding(
                    start = 20.dp,
                    top = topPadding + 12.dp,
                    end = 20.dp,
                    bottom = 24.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { index ->
                Box(
                    modifier =
                        Modifier
                            .width(if (index == 0) 92.dp else 108.dp)
                            .height(36.dp)
                            .graphicsLayer { alpha = shimmerAlphaProvider() }
                            .clip(CircleShape)
                            .background(
                                if (index == 0) {
                                    FridgeUiTokens.SkeletonMint
                                } else {
                                    FridgeUiTokens.SegmentTrack
                                },
                            ),
                )
            }
        }

        repeat(3) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = FridgeUiTokens.CardSurface,
                border = BorderStroke(1.dp, FridgeUiTokens.CardOutline),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .graphicsLayer { alpha = shimmerAlphaProvider() },
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(76.dp, 68.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(FridgeUiTokens.SkeletonMint),
                        )
                        Box(
                            modifier =
                                Modifier
                                    .size(52.dp, 88.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(FridgeUiTokens.SegmentTrack),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.5f)
                                .height(15.dp)
                                .clip(CircleShape)
                                .background(FridgeUiTokens.SkeletonMint),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier =
                            Modifier
                                .width(96.dp)
                                .height(11.dp)
                                .clip(CircleShape)
                                .background(FridgeUiTokens.SegmentTrack),
                    )
                }
            }
        }
    }
}

@Composable
private fun FridgeErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = FridgeUiTokens.CardSurface,
        border = BorderStroke(1.dp, FridgeUiTokens.CardOutline),
        shadowElevation = 4.dp,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(FridgeUiTokens.ErrorBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = FridgeUiTokens.ErrorFg,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.fridge_error_title),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = FridgeUiTokens.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                fontFamily = BodyFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = FridgeUiTokens.InkSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = FridgeUiTokens.Emerald,
                        contentColor = Color.White,
                    ),
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    text = stringResource(R.string.fridge_action_retry),
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FridgeFormBottomSheet(
    sheet: FridgeDialogState,
    isSubmitting: Boolean,
    onInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onInviteRetry: () -> Unit = {},
    onInviteRotateRequest: () -> Unit = {},
    onInviteRotateConfirm: () -> Unit = {},
    onInviteRotateDismiss: () -> Unit = {},
    onInviteCopied: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isInspection = LocalInspectionMode.current
    val density = LocalDensity.current
    val isImeVisible = !isInspection && WindowInsets.ime.getBottom(density) > 0
    val isEditable =
        sheet is FridgeDialogState.Create ||
            sheet is FridgeDialogState.JoinByCode ||
            (sheet is FridgeDialogState.Details && sheet.isEditable)
    val titleRes =
        when (sheet) {
            is FridgeDialogState.Create -> R.string.fridge_sheet_create_title
            is FridgeDialogState.Details -> R.string.fridge_sheet_details_title
            is FridgeDialogState.JoinByCode -> R.string.fridge_sheet_join_title
        }
    val confirmRes =
        when (sheet) {
            is FridgeDialogState.Create -> R.string.fridge_action_create_confirm
            is FridgeDialogState.Details -> R.string.fridge_action_save
            is FridgeDialogState.JoinByCode -> R.string.fridge_join_action_submit
        }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = FridgeUiTokens.SheetSurface,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(FridgeUiTokens.DragHandle),
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.fillMaxWidth()) {
                CircularIconButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    visualSize = 36.dp,
                    contentDescription = stringResource(R.string.fridge_action_close),
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = FridgeUiTokens.InkPrimary,
                    )
                }

                Text(
                    text = stringResource(titleRes),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = FridgeUiTokens.InkPrimary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (sheet) {
                    is FridgeDialogState.JoinByCode -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.fridge_join_card_subtitle),
                            fontFamily = BodyFontFamily,
                            fontSize = 13.5.sp,
                            color = FridgeUiTokens.InkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        )
                        InviteCodeInputField(
                            value = sheet.codeInput,
                            errorMessage = sheet.errorMessage,
                            enabled = !isSubmitting,
                            onValueChange = onInputChange,
                            onSubmit = {
                                if (!isSubmitting &&
                                    sheet.codeInput.length >= JoinFridgeByInviteCodeUseCase.MIN_LENGTH
                                ) {
                                    onConfirm()
                                }
                            },
                        )
                    }

                    is FridgeDialogState.Create,
                    is FridgeDialogState.Details,
                    -> {
                        val nameInput =
                            when (sheet) {
                                is FridgeDialogState.Create -> sheet.nameInput
                                is FridgeDialogState.Details -> sheet.nameInput
                                is FridgeDialogState.JoinByCode -> ""
                            }

                        AnimatedVisibility(
                            visible = !(isEditable && isImeVisible),
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Spacer(modifier = Modifier.height(10.dp))

                                Box(
                                    modifier =
                                        Modifier
                                            .size(92.dp)
                                            .clip(CircleShape)
                                            .background(FridgeUiTokens.MintSurface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.illu_fridge_emerald),
                                        contentDescription = stringResource(R.string.fridge_illustration_desc),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(80.dp),
                                    )
                                }

                                if (sheet is FridgeDialogState.Details) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    RoleInlineBadge(role = sheet.fridge.role)
                                }

                                Spacer(modifier = Modifier.height(18.dp))
                            }
                        }

                        if (isEditable) {
                            QuickPresetChipsSection(
                                currentName = nameInput,
                                enabled = !isSubmitting,
                                onSelectPreset = onInputChange,
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            var isFieldFocused by remember { mutableStateOf(false) }
                            val hasError = sheet.errorMessage != null
                            val fieldBorderColor by animateColorAsState(
                                targetValue =
                                    when {
                                        hasError -> FridgeUiTokens.ErrorFg
                                        isFieldFocused -> FridgeUiTokens.Emerald
                                        else -> FridgeUiTokens.CardOutline
                                    },
                                animationSpec = tween(durationMillis = 180),
                                label = "SheetFieldBorder",
                            )
                            val borderWidth = if (isFieldFocused || hasError) 1.5.dp else 1.dp

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = FridgeUiTokens.InputFill,
                                border = BorderStroke(borderWidth, fieldBorderColor),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = onInputChange,
                                    enabled = !isSubmitting,
                                    singleLine = true,
                                    isError = hasError,
                                    label = { Text(stringResource(R.string.fridge_field_name_label)) },
                                    placeholder = {
                                        Text(stringResource(R.string.fridge_field_name_placeholder))
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions =
                                        KeyboardActions(
                                            onDone = { if (!isSubmitting) onConfirm() },
                                        ),
                                    colors =
                                        OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Color.Transparent,
                                            unfocusedBorderColor = Color.Transparent,
                                            errorBorderColor = Color.Transparent,
                                            disabledBorderColor = Color.Transparent,
                                            focusedLabelColor = FridgeUiTokens.EmeraldDeep,
                                            cursorColor = FridgeUiTokens.Emerald,
                                        ),
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { isFieldFocused = it.isFocused }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }

                            val errorText = sheet.errorMessage
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = errorText ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FridgeUiTokens.ErrorFg,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${nameInput.trim().length}/${ValidateFridgeNameUseCase.MAX_LENGTH}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FridgeUiTokens.InkMuted,
                                )
                            }
                        } else if (sheet is FridgeDialogState.Details) {
                            SheetInfoField(
                                label = stringResource(R.string.fridge_field_name_label),
                                value = sheet.fridge.name,
                                iconRes = resolveFridgeIcon(sheet.fridge),
                                iconTint = resolveInactiveIconTint(sheet.fridge),
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            SheetInfoField(
                                label = stringResource(R.string.fridge_field_role_label),
                                value = stringResource(roleLabelRes(sheet.fridge.role)),
                                iconRes = roleIconRes(sheet.fridge.role),
                                iconTint = roleFgColor(sheet.fridge.role),
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FridgeUiTokens.CanvasTop,
                                border = BorderStroke(1.dp, FridgeUiTokens.MintBorder),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.fridge_details_readonly_note),
                                    fontFamily = BodyFontFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = FridgeUiTokens.InkSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                )
                            }
                        }

                        if (sheet is FridgeDialogState.Details) {
                            Spacer(modifier = Modifier.height(14.dp))
                            if (sheet.fridge.canRename) {
                                InviteSection(
                                    invite = sheet.invite,
                                    fridgeName = sheet.fridge.name,
                                    isRotating = sheet.isRotating,
                                    onRetry = onInviteRetry,
                                    onRotateRequest = onInviteRotateRequest,
                                    onCopied = onInviteCopied,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.fridge_invite_member_only),
                                    fontFamily = BodyFontFamily,
                                    fontSize = 13.sp,
                                    color = FridgeUiTokens.InkMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (isEditable) {
                Spacer(modifier = Modifier.height(12.dp))
                val canSubmit =
                    when (sheet) {
                        is FridgeDialogState.JoinByCode -> {
                            !isSubmitting &&
                                sheet.codeInput.length >= JoinFridgeByInviteCodeUseCase.MIN_LENGTH
                        }

                        else -> {
                            !isSubmitting
                        }
                    }
                GradientPrimaryButton(
                    text = stringResource(confirmRes),
                    enabled = canSubmit,
                    isLoading = isSubmitting,
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (sheet is FridgeDialogState.Details && sheet.showRotateConfirm) {
        AlertDialog(
            onDismissRequest = onInviteRotateDismiss,
            containerColor = FridgeUiTokens.SheetSurface,
            title = {
                Text(
                    text = stringResource(R.string.fridge_invite_rotate_title),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = FridgeUiTokens.InkPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.fridge_invite_rotate_message),
                    fontFamily = BodyFontFamily,
                    fontSize = 14.sp,
                    color = FridgeUiTokens.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = onInviteRotateConfirm) {
                    Text(
                        text = stringResource(R.string.fridge_invite_rotate),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = FridgeUiTokens.EmeraldDeep,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onInviteRotateDismiss) {
                    Text(
                        text = stringResource(R.string.fridge_invite_cancel),
                        fontFamily = BodyFontFamily,
                        color = FridgeUiTokens.InkMuted,
                    )
                }
            },
        )
    }
}

@Composable
private fun InviteSection(
    invite: InviteState,
    fridgeName: String,
    isRotating: Boolean,
    onRetry: () -> Unit,
    onRotateRequest: () -> Unit,
    onCopied: () -> Unit,
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.fridge_invite_section_title),
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = FridgeUiTokens.InkMuted,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = FridgeUiTokens.MintSurface,
            border = BorderStroke(1.dp, FridgeUiTokens.MintBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            when (invite) {
                InviteState.Hidden -> {
                    Unit
                }

                InviteState.Loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            color = FridgeUiTokens.Emerald,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.fridge_invite_loading),
                            fontFamily = BodyFontFamily,
                            fontSize = 13.sp,
                            color = FridgeUiTokens.InkMuted,
                        )
                    }
                }

                is InviteState.Error -> {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = invite.message,
                            fontFamily = BodyFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            color = FridgeUiTokens.ErrorFg,
                            modifier = Modifier.weight(1f),
                        )
                        InviteActionChip(
                            text = stringResource(R.string.fridge_invite_retry),
                            onClick = onRetry,
                            enabled = true,
                        )
                    }
                }

                InviteState.Missing -> {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fridge_invite_missing),
                            fontFamily = BodyFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            color = FridgeUiTokens.InkSecondary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        InviteActionChip(
                            text = stringResource(R.string.fridge_invite_create),
                            onClick = onRotateRequest,
                            enabled = !isRotating,
                            isLoading = isRotating,
                            iconRes = R.drawable.ic_fridge_invite,
                            filled = true,
                            modifier = Modifier.testTag("fwInviteRotate"),
                        )
                    }
                }

                is InviteState.Ready -> {
                    val expiresLabel = invite.expiresAt?.let(::formatInviteExpiry).orEmpty()
                    val shareText =
                        stringResource(
                            R.string.fridge_invite_share_text,
                            fridgeName,
                            invite.code,
                            expiresLabel,
                        )
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = formatInviteCodeDisplay(invite.code),
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 28.sp,
                            letterSpacing = 4.sp,
                            color = FridgeUiTokens.InkPrimary,
                            modifier =
                                Modifier
                                    .testTag("fwInviteCode")
                                    .semantics {
                                        contentDescription =
                                            invite.code
                                    },
                        )
                        if (expiresLabel.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.fridge_invite_expires_at, expiresLabel),
                                fontFamily = BodyFontFamily,
                                fontSize = 13.sp,
                                color = FridgeUiTokens.InkMuted,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            InviteActionChip(
                                text = stringResource(R.string.fridge_invite_copy),
                                onClick = {
                                    val manager = context.getSystemService(ClipboardManager::class.java)
                                    manager?.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "fridge_invite_code",
                                            invite.code,
                                        ),
                                    )
                                    onCopied()
                                },
                                enabled = !isRotating,
                                iconRes = R.drawable.ic_fridge_copy,
                                modifier = Modifier.weight(1f).testTag("fwInviteCopy"),
                            )
                            InviteActionChip(
                                text = stringResource(R.string.fridge_invite_share),
                                onClick = {
                                    val sendIntent =
                                        Intent(Intent.ACTION_SEND)
                                            .setType("text/plain")
                                            .putExtra(Intent.EXTRA_TEXT, shareText)
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, null),
                                    )
                                },
                                enabled = !isRotating,
                                iconRes = R.drawable.ic_fridge_share,
                                modifier = Modifier.weight(1f).testTag("fwInviteShare"),
                            )
                        }
                        TextButton(
                            onClick = onRotateRequest,
                            enabled = !isRotating,
                            modifier = Modifier.testTag("fwInviteRotate"),
                        ) {
                            if (isRotating) {
                                CircularProgressIndicator(
                                    color = FridgeUiTokens.EmeraldDeep,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = stringResource(R.string.fridge_invite_rotate),
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = FridgeUiTokens.EmeraldDeep,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InviteActionChip(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    @DrawableRes iconRes: Int? = null,
    filled: Boolean = false,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (filled) FridgeUiTokens.Emerald else FridgeUiTokens.CardSurface,
        border = BorderStroke(1.dp, if (filled) FridgeUiTokens.Emerald else FridgeUiTokens.MintBorder),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = if (filled) Color.White else FridgeUiTokens.EmeraldDeep,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (filled) Color.White else FridgeUiTokens.EmeraldDeep,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (filled) Color.White else FridgeUiTokens.EmeraldDeep,
            )
        }
    }
}

private val inviteExpiryFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private fun formatInviteExpiry(instant: java.time.Instant): String =
    instant.atZone(ZoneId.systemDefault()).format(inviteExpiryFormatter)

private fun formatInviteCodeDisplay(code: String): String =
    code
        .filter { !it.isWhitespace() }
        .uppercase(Locale.ROOT)
        .chunked(4)
        .joinToString(" ")

@Composable
private fun RoleInlineBadge(role: FridgeRole) {
    val bgColor =
        when (role) {
            FridgeRole.OWNER -> FridgeUiTokens.RoleOwnerBg
            FridgeRole.EDITOR -> FridgeUiTokens.RoleEditorBg
            FridgeRole.VIEWER -> FridgeUiTokens.RoleViewerBg
        }
    val fgColor = roleFgColor(role)

    Surface(
        shape = CircleShape,
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(roleIconRes(role)),
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(roleLabelRes(role)),
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = fgColor,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickPresetChipsSection(
    currentName: String,
    enabled: Boolean,
    onSelectPreset: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.fridge_preset_title),
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = FridgeUiTokens.InkMuted,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FRIDGE_PRESETS.forEach { preset ->
                val label = stringResource(preset.labelRes)
                val isSelected = currentName.trim().equals(label, ignoreCase = true)
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) FridgeUiTokens.MintSurface else FridgeUiTokens.CardSurface,
                    animationSpec = tween(durationMillis = 180),
                    label = "PresetBg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) FridgeUiTokens.Emerald else FridgeUiTokens.CardOutline,
                    animationSpec = tween(durationMillis = 180),
                    label = "PresetBorder",
                )
                Surface(
                    onClick = { onSelectPreset(label) },
                    enabled = enabled,
                    shape = CircleShape,
                    color = bgColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.heightIn(min = 36.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(preset.iconRes),
                            contentDescription = null,
                            tint = if (isSelected) FridgeUiTokens.Emerald else FridgeUiTokens.DeepPine,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = label,
                            fontFamily = BodyFontFamily,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = if (isSelected) FridgeUiTokens.ForestInk else FridgeUiTokens.InkSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetInfoField(
    label: String,
    value: String,
    @DrawableRes iconRes: Int,
    iconTint: Color,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FridgeUiTokens.CardSurface,
        border = BorderStroke(1.dp, FridgeUiTokens.CardOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(FridgeUiTokens.MintSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = FridgeUiTokens.InkMuted,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = FridgeUiTokens.InkPrimary,
                )
            }
        }
    }
}

private fun readClipboardText(context: android.content.Context): String? =
    runCatching {
        val manager = context.getSystemService(ClipboardManager::class.java)
        manager
            ?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
    }.getOrNull()

@DrawableRes
private fun resolveFridgeIcon(fridge: Fridge): Int {
    val lowered = fridge.name.lowercase(VIETNAMESE_LOCALE)
    return when {
        lowered.contains("trọ") ||
            lowered.contains("mini") ||
            lowered.contains("phòng") ||
            lowered.contains("phụ") -> R.drawable.ic_fridge_dorm

        fridge.role == FridgeRole.EDITOR || fridge.role == FridgeRole.VIEWER -> R.drawable.ic_fridge_shared

        else -> R.drawable.ic_fridge_kitchen
    }
}

private fun resolveInactiveIconTint(fridge: Fridge): Color =
    when {
        fridge.role == FridgeRole.EDITOR -> FridgeUiTokens.RoleEditorFg
        fridge.role == FridgeRole.VIEWER -> FridgeUiTokens.RoleViewerFg
        else -> FridgeUiTokens.DeepPine
    }

@StringRes
private fun roleLabelRes(role: FridgeRole): Int =
    when (role) {
        FridgeRole.OWNER -> R.string.fridge_role_owner
        FridgeRole.EDITOR -> R.string.fridge_role_editor
        FridgeRole.VIEWER -> R.string.fridge_role_viewer
    }

@DrawableRes
private fun roleIconRes(role: FridgeRole): Int =
    when (role) {
        FridgeRole.OWNER -> R.drawable.ic_fridge_role_owner
        FridgeRole.EDITOR -> R.drawable.ic_fridge_role_editor
        FridgeRole.VIEWER -> R.drawable.ic_fridge_role_viewer
    }

private fun roleFgColor(role: FridgeRole): Color =
    when (role) {
        FridgeRole.OWNER -> FridgeUiTokens.RoleOwnerFg
        FridgeRole.EDITOR -> FridgeUiTokens.RoleEditorFg
        FridgeRole.VIEWER -> FridgeUiTokens.RoleViewerFg
    }

@Preview(name = "Fridge Content · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FridgeManagementContentPreview() {
    FridgeWiseTheme {
        FridgeManagementScreen(
            state =
                FridgeManagementUiState.Content(
                    fridges =
                        listOf(
                            Fridge(id = "1", name = "Tủ bếp chính", role = FridgeRole.OWNER),
                            Fridge(id = "2", name = "Tủ chung phòng trọ", role = FridgeRole.EDITOR),
                            Fridge(id = "3", name = "Tủ nhà ngoại", role = FridgeRole.VIEWER),
                            Fridge(id = "4", name = "Tủ văn phòng", role = FridgeRole.OWNER),
                        ),
                    activeFridgeId = "1",
                ),
            onBack = {},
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

@Preview(name = "Fridge Empty · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FridgeManagementEmptyPreview() {
    FridgeWiseTheme {
        FridgeManagementScreen(
            state = FridgeManagementUiState.Empty(),
            onBack = {},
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

@Preview(name = "Fridge Loading · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FridgeManagementLoadingPreview() {
    FridgeWiseTheme {
        FridgeManagementScreen(
            state = FridgeManagementUiState.Loading,
            onBack = {},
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

@Preview(name = "Fridge Error · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FridgeManagementErrorPreview() {
    FridgeWiseTheme {
        FridgeManagementScreen(
            state = FridgeManagementUiState.Error(message = "Không thể kết nối máy chủ. Vui lòng thử lại."),
            onBack = {},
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
