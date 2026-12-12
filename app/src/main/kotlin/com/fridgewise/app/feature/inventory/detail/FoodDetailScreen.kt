package com.fridgewise.app.feature.inventory.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.feature.fridge.FridgeUiTokens
import com.fridgewise.app.feature.ingredient.resolveIngredientArtwork
import com.fridgewise.app.feature.inventory.domain.ExpiryStatus
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodLot
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.StockChange
import com.fridgewise.app.feature.inventory.domain.StockEvent
import com.fridgewise.app.feature.inventory.domain.StockEventType

/*
 * F23-B lot detail, V2 layout (Claude Design canvas "FridgeWise F23 Chi tiết lô", row V2):
 * full-bleed hero with the lot's emoji, a white sheet over it, pastel fact chips, a remaining-quantity
 * ring, Info / History tabs and a fixed bottom action bar. References: Cooklist, Potto, NeatEat.
 */

@Composable
fun FoodDetailRoute(
    onBack: () -> Unit,
    onSignInAgain: () -> Unit,
    viewModel: FoodDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is FoodDetailEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }
    FoodDetailScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRetry = viewModel::load,
        onSignInAgain = onSignInAgain,
        onOpenSheet = viewModel::openSheet,
        onDismissSheet = viewModel::dismissSheet,
        onSheetInputChanged = viewModel::onSheetInputChanged,
        onSaveEdit = viewModel::saveEdit,
        onChangeStock = viewModel::changeStock,
        onRetryStock = viewModel::retryStockChange,
    )
}

@Composable
fun FoodDetailScreen(
    state: FoodDetailUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onRetry: () -> Unit = {},
    onSignInAgain: () -> Unit = {},
    onOpenSheet: (FoodSheet) -> Unit = {},
    onDismissSheet: () -> Unit = {},
    onSheetInputChanged: () -> Unit = {},
    onSaveEdit: (FoodEdit) -> Unit = {},
    onChangeStock: (StockChange) -> Unit = {},
    onRetryStock: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        containerColor = PageBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets =
            androidx.compose.foundation.layout
                .WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                FoodDetailUiState.Loading -> {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = FridgeUiTokens.Emerald)
                        Text("Đang tải…", Modifier.padding(top = 12.dp), color = FridgeUiTokens.InkMuted)
                    }
                    FloatingBack(onBack, Modifier.align(Alignment.TopStart))
                }

                is FoodDetailUiState.Error -> {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp).testTag(FoodDetailTags.ERROR),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Button(
                            onClick =
                                when {
                                    state.requiresSignIn -> onSignInAgain
                                    state.canRetry -> onRetry
                                    else -> onBack
                                },
                            modifier = Modifier.padding(top = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FridgeUiTokens.Emerald),
                        ) {
                            Text(
                                when {
                                    state.requiresSignIn -> "Đăng nhập lại"
                                    state.canRetry -> "Thử lại"
                                    else -> "Về danh sách"
                                },
                            )
                        }
                    }
                    FloatingBack(onBack, Modifier.align(Alignment.TopStart))
                }

                is FoodDetailUiState.Content -> {
                    FoodDetailContent(state, onBack, onOpenSheet)
                    if (state.canEdit) {
                        BottomActionBar(onOpenSheet, Modifier.align(Alignment.BottomCenter))
                    }
                    FoodDetailSheets(
                        state = state,
                        onDismiss = onDismissSheet,
                        onInputChanged = onSheetInputChanged,
                        onSaveEdit = onSaveEdit,
                        onChangeStock = onChangeStock,
                        onRetryStock = onRetryStock,
                        onOpenDiscard = { onOpenSheet(FoodSheet.DISCARD) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FoodDetailContent(
    state: FoodDetailUiState.Content,
    onBack: () -> Unit,
    onOpenSheet: (FoodSheet) -> Unit,
) {
    val food = state.food
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        Hero(food)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .testTag(FoodDetailTags.CONTENT),
        ) {
            Spacer(Modifier.height(HeroHeight - SheetOverlap))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 600.dp)
                    .background(Color.White, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .padding(horizontal = 20.dp)
                    .padding(top = 22.dp, bottom = if (state.canEdit) 120.dp else 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.isRefreshing) {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().height(2.dp),
                        color = FridgeUiTokens.Emerald,
                        trackColor = FridgeUiTokens.SegmentTrack,
                    )
                }
                TitleBlock(food)
                FactChips(food, state.expiry)
                QuantityRing(food, state.events)
                state.readOnlyReason?.let { ReadOnlyBanner(it, state.events) }
                Tabs(tab, state.events.size) { tab = it }
                if (tab == 0) {
                    InfoList(state, onOpenSheet)
                } else {
                    HistoryList(state.events)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingBack(onBack)
            StatusPill(food.status, state.expiry)
        }
    }
}

@Composable
private fun Hero(food: FoodLot) {
    val fallbackPainter =
        painterResource(
            resolveIngredientArtwork(
                name = food.name,
                imageAsset = food.imageAsset,
                category = food.category,
            ),
        )
    Box(
        Modifier
            .fillMaxWidth()
            .height(HeroHeight)
            .background(HeroBg),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .padding(top = 24.dp)
                .size(164.dp)
                .shadow(18.dp, CircleShape, ambientColor = ShadowInk, spotColor = ShadowInk)
                .clip(CircleShape)
                .background(Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = food.imageUrl,
                contentDescription = food.name,
                contentScale = ContentScale.Fit,
                placeholder = fallbackPainter,
                fallback = fallbackPainter,
                error = fallbackPainter,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                        .alpha(if (food.status == FoodStatus.ACTIVE) 1f else CLOSED_LOT_ALPHA),
            )
        }
    }
}

@Composable
private fun FloatingBack(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledIconButton(
        onClick = onBack,
        modifier =
            modifier
                .padding(start = 0.dp)
                .size(44.dp)
                .shadow(6.dp, CircleShape, ambientColor = ShadowInk, spotColor = ShadowInk)
                .testTag(FoodDetailTags.BACK),
        shape = CircleShape,
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = Color.White,
                contentColor = FridgeUiTokens.ForestInk,
            ),
    ) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Quay lại")
    }
}

/** Top-right pill: expiry while the lot is in the fridge; once closed, why it left (F23-C — no stale "Dùng hôm nay"). */
@Composable
private fun StatusPill(
    status: FoodStatus,
    expiry: ExpiryStatus,
) {
    val (background, foreground, text) =
        when (status) {
            FoodStatus.ACTIVE -> Triple(Color.White, expiry.colors().second, expiry.label())
            FoodStatus.DISCARDED -> Triple(FridgeUiTokens.ErrorBg, FridgeUiTokens.ErrorFg, "Đã bỏ đi")
            FoodStatus.CONSUMED -> Triple(FridgeUiTokens.MintSurface, FridgeUiTokens.EmeraldDeep, "Đã dùng hết")
        }
    Surface(
        color = background,
        shape = RoundedCornerShape(50),
        modifier =
            Modifier
                .shadow(6.dp, RoundedCornerShape(50), ambientColor = ShadowInk, spotColor = ShadowInk)
                .testTag(FoodDetailTags.EXPIRY_CHIP),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (status == FoodStatus.DISCARDED) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(text, color = foreground, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TitleBlock(food: FoodLot) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            food.category.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = FridgeUiTokens.Emerald,
        )
        Text(
            food.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = FridgeUiTokens.ForestInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FactChips(
    food: FoodLot,
    expiry: ExpiryStatus,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val expiryText = food.expiryDate?.let { "HSD ${it.dayMonth()}" } ?: "Chưa có HSD"
        if (food.status == FoodStatus.ACTIVE) {
            FactChip("${food.qty.quantityText()} ${food.unit} còn lại", ChipGreenBg, FridgeUiTokens.EmeraldDeep)
            val (bg, fg) = expiry.colors()
            FactChip(expiryText, bg, fg)
            food.priceVnd?.let { FactChip(it.vnd(), ChipBlueBg, ChipBlueFg) }
        } else {
            // A closed lot no longer expires or holds value: neutral chips, no warning colours (F23-C).
            val quantity = "${food.qty.quantityText()} / ${food.initialQty.quantityText()} ${food.unit}"
            FactChip(quantity, ChipGrayBg, FridgeUiTokens.InkSecondary)
            FactChip(expiryText, ChipGrayBg, FridgeUiTokens.InkSecondary)
            food.priceVnd?.let { FactChip(it.vnd(), ChipGrayBg, FridgeUiTokens.InkSecondary) }
        }
    }
}

@Composable
private fun FactChip(
    text: String,
    background: Color,
    foreground: Color,
) {
    Text(
        text,
        color = foreground,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        modifier =
            Modifier
                .background(background, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun QuantityRing(
    food: FoodLot,
    events: List<StockEvent>,
) {
    val fraction =
        if (food.initialQty.signum() > 0) (food.qty.toFloat() / food.initialQty.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = ShadowInk, spotColor = ShadowInk)
            .background(Color.White, RoundedCornerShape(24.dp))
            .padding(16.dp)
            .testTag(FoodDetailTags.QUANTITY),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(
            fraction = fraction,
            size = 96.dp,
            stroke = 10.dp,
            label = "Còn ${(fraction * 100).toInt()} phần trăm",
            trackColor =
                if (food.status ==
                    FoodStatus.DISCARDED
                ) {
                    FridgeUiTokens.ErrorBg
                } else {
                    FridgeUiTokens.SegmentTrack
                },
        ) {
            Text(
                food.qty.quantityText(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = FridgeUiTokens.ForestInk,
            )
            Text(
                "/ ${food.initialQty.quantityText()} ${food.unit}",
                style = MaterialTheme.typography.labelSmall,
                color = FridgeUiTokens.InkMuted,
            )
        }
        Spacer(Modifier.width(18.dp))
        val summary = lotSummary(food, events)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                summary.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = FridgeUiTokens.ForestInk,
            )
            summary.lines.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall, color = FridgeUiTokens.InkMuted)
            }
        }
    }
}

/** Potto-style progress ring; [content] sits in the middle. */
@Composable
internal fun Ring(
    fraction: Float,
    size: Dp,
    stroke: Dp,
    label: String,
    secondaryFraction: Float? = null,
    trackColor: Color = FridgeUiTokens.SegmentTrack,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.size(size).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val inset = width / 2
            val arcSize = Size(this.size.width - width, this.size.height - width)
            val topLeft = Offset(inset, inset)
            drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = Stroke(width))
            secondaryFraction?.let {
                drawArc(FridgeUiTokens.MintBorder, -90f, 360f * it, false, topLeft, arcSize, style = Stroke(width))
            }
            if (fraction > 0f) {
                drawArc(
                    FridgeUiTokens.Emerald,
                    -90f,
                    360f * fraction,
                    false,
                    topLeft,
                    arcSize,
                    style = Stroke(width, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun Tabs(
    selected: Int,
    historyCount: Int,
    onSelect: (Int) -> Unit,
) {
    Column {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf(
                "Thông tin",
                if (historyCount >
                    0
                ) {
                    "Lịch sử · $historyCount"
                } else {
                    "Lịch sử"
                },
            ).forEachIndexed { index, title ->
                val isSelected = index == selected
                Column(
                    Modifier
                        .width(IntrinsicSize.Max)
                        .selectable(selected = isSelected, role = Role.Tab) { onSelect(index) }
                        .padding(top = 4.dp)
                        .testTag(if (index == 0) FoodDetailTags.TAB_INFO else FoodDetailTags.HISTORY),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) FridgeUiTokens.ForestInk else FridgeUiTokens.InkMuted,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    Box(
                        Modifier
                            .height(3.dp)
                            .fillMaxWidth()
                            .background(
                                if (isSelected) FridgeUiTokens.Emerald else Color.Transparent,
                                RoundedCornerShape(2.dp),
                            ),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
    }
}

@Composable
private fun InfoList(
    state: FoodDetailUiState.Content,
    onOpenSheet: (FoodSheet) -> Unit,
) {
    val food = state.food
    val edit = state.canEdit
    Column {
        InfoRow(DotGreen, "Tên", food.name, FoodSheet.NAME.takeIf { edit }, onOpenSheet)
        InfoRow(
            DotAmber,
            "Hạn sử dụng",
            food.expiryDate?.let { "${it.dayMonthYear()} · ${food.expirySource.label()}" } ?: "Chưa có HSD",
            FoodSheet.EXPIRY.takeIf { edit },
            onOpenSheet,
        )
        InfoRow(DotBlue, "Nhóm", food.category, FoodSheet.CATEGORY.takeIf { edit }, onOpenSheet)
        InfoRow(
            DotBlue,
            "Giá",
            food.priceVnd?.vnd() ?: "Chưa có giá",
            FoodSheet.PRICE.takeIf { edit && food.isPriceEditable },
            onOpenSheet,
        )
        food.purchasedAt?.let { InfoRow(DotGray, "Ngày nhập", it.dateText(), null, onOpenSheet) }
        InfoRow(DotGray, "Cập nhật lần cuối", food.updatedAt.dateTimeText(), null, onOpenSheet)
    }
}

@Composable
private fun InfoRow(
    dot: Color,
    label: String,
    value: String,
    sheet: FoodSheet?,
    onOpenSheet: (FoodSheet) -> Unit,
) {
    val clickable =
        if (sheet != null) {
            Modifier.clickable(onClickLabel = "Sửa $label") { onOpenSheet(sheet) }.testTag(FoodDetailTags.edit(sheet))
        } else {
            Modifier
        }
    Row(
        clickable.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(dot, CircleShape))
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = FridgeUiTokens.InkMuted,
            maxLines = 1,
        )
        Spacer(Modifier.width(12.dp))
        // Value hugs the right edge, next to the chevron.
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = FridgeUiTokens.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        if (sheet != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = ChevronGray)
        } else {
            Spacer(Modifier.width(24.dp))
        }
    }
}

@Composable
private fun HistoryList(events: List<StockEvent>) {
    if (events.isEmpty()) {
        Text("Chưa có thay đổi nào.", color = FridgeUiTokens.InkMuted, modifier = Modifier.padding(vertical = 8.dp))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        events.forEach { event ->
            val (icon, bg, fg) = event.type.style()
            Row(
                Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(18.dp), ambientColor = ShadowInk, spotColor = ShadowInk)
                    .background(Color.White, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).background(bg, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        event.title(),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = FridgeUiTokens.InkPrimary,
                    )
                    Text(
                        listOfNotNull(
                            event.actorName ?: "Thành viên cũ",
                            event.createdAt.dateTimeText(),
                            event.reason?.discardReasonLabel()?.takeIf { event.type == StockEventType.DISCARD },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = FridgeUiTokens.InkMuted,
                    )
                }
                Text(
                    event.signedAmount(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                )
            }
        }
    }
}

@Composable
private fun ReadOnlyBanner(
    reason: ReadOnlyReason,
    events: List<StockEvent>,
) {
    val (background, foreground, text) =
        when (reason) {
            ReadOnlyReason.VIEWER -> {
                Triple(FridgeUiTokens.RoleViewerBg, FridgeUiTokens.RoleViewerFg, "Bạn chỉ có quyền xem tủ này")
            }

            ReadOnlyReason.CONSUMED -> {
                Triple(FridgeUiTokens.MintSurface, FridgeUiTokens.EmeraldDeep, "Đã dùng hết")
            }

            ReadOnlyReason.DISCARDED -> {
                // When and why now sit in the quantity card (lotSummary).
                Triple(FridgeUiTokens.ErrorBg, FridgeUiTokens.ErrorFg, "Lô đã rời khỏi tủ · chỉ xem, không sửa được")
            }
        }
    Row(
        Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag(FoodDetailTags.READ_ONLY_BANNER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Info, contentDescription = null, tint = foreground)
        Spacer(Modifier.width(10.dp))
        Text(text, color = foreground, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/** NeatEat-style fixed action bar: discard and recount as round buttons, "Đã dùng" as the main action. */
@Composable
private fun BottomActionBar(
    onOpenSheet: (FoodSheet) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .shadow(
                16.dp,
                RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                ambientColor = ShadowInk,
                spotColor = ShadowInk,
            ).background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundAction(
            Icons.Default.Delete,
            "Bỏ đi lô này",
            DiscardBg,
            FridgeUiTokens.ErrorFg,
            FoodDetailTags.DISCARD_BUTTON,
        ) {
            onOpenSheet(FoodSheet.DISCARD)
        }
        RoundAction(
            Icons.Default.Create,
            "Sửa số lượng",
            FridgeUiTokens.MintSurface,
            FridgeUiTokens.EmeraldDeep,
            FoodDetailTags.RECOUNT_BUTTON,
        ) {
            onOpenSheet(FoodSheet.RECOUNT)
        }
        Button(
            onClick = { onOpenSheet(FoodSheet.STOCK) },
            modifier = Modifier.weight(1f).height(56.dp).testTag(FoodDetailTags.STOCK_BUTTON),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FridgeUiTokens.Emerald),
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Đã dùng", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RoundAction(
    icon: ImageVector,
    description: String,
    background: Color,
    foreground: Color,
    tag: String,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(56.dp).testTag(tag),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = background, contentColor = foreground),
    ) {
        Icon(icon, contentDescription = description)
    }
}

private fun ExpiryStatus.colors(): Pair<Color, Color> =
    when (this) {
        is ExpiryStatus.Expired -> FridgeUiTokens.ErrorBg to FridgeUiTokens.ErrorFg
        ExpiryStatus.UseToday, is ExpiryStatus.ExpiringSoon -> WarnBg to WarnFg
        is ExpiryStatus.Fresh -> ChipVioletBg to ChipVioletFg
        ExpiryStatus.NoDate -> ChipGrayBg to FridgeUiTokens.InkMuted
    }

private data class EventStyle(
    val icon: ImageVector,
    val background: Color,
    val foreground: Color,
)

private fun StockEventType.style(): EventStyle =
    when (this) {
        StockEventType.PURCHASE -> {
            EventStyle(Icons.Default.ShoppingCart, ChipGrayBg, FridgeUiTokens.InkSecondary)
        }

        StockEventType.CONSUME -> {
            EventStyle(Icons.Default.Check, ChipGreenBg, FridgeUiTokens.EmeraldDeep)
        }

        StockEventType.DISCARD -> {
            EventStyle(Icons.Default.Delete, FridgeUiTokens.ErrorBg, FridgeUiTokens.ErrorFg)
        }

        StockEventType.ADJUSTMENT_IN, StockEventType.ADJUSTMENT_OUT -> {
            EventStyle(
                Icons.Default.Create,
                ChipBlueBg,
                ChipBlueFg,
            )
        }
    }

private fun StockEvent.title(): String =
    when (type) {
        StockEventType.PURCHASE -> "Nhập kho"
        StockEventType.CONSUME -> "Đã dùng"
        StockEventType.DISCARD -> "Bỏ đi"
        StockEventType.ADJUSTMENT_IN, StockEventType.ADJUSTMENT_OUT -> "Sửa số lượng"
    }

private fun StockEvent.signedAmount(): String {
    val sign = if (deltaQty.signum() >= 0) "+" else "−"
    return "$sign${deltaQty.abs().quantityText()} $unit"
}

private val HeroHeight = 300.dp
private val SheetOverlap = 32.dp
private val PageBg = Color(0xFFF6F8F6)
private val HeroBg = Color(0xFFDDF2E5)
private val ShadowInk = Color(0x290E3A26)
private val Divider = Color(0xFFEAF0EC)
private val ChevronGray = Color(0xFF9AB0A3)
private val ChipGreenBg = Color(0xFFE3F5E9)
private val ChipBlueBg = Color(0xFFE3EEFB)
private val ChipBlueFg = Color(0xFF1C4F80)
private val ChipVioletBg = Color(0xFFEDE9FB)
private val ChipVioletFg = Color(0xFF4B3A8C)
private val ChipGrayBg = Color(0xFFF1F4F2)
private const val CLOSED_LOT_ALPHA = 0.7f
private val DiscardBg = Color(0xFFFDECEA)
private val DotGreen = Color(0xFF0E8F4E)
private val DotAmber = Color(0xFFE0A020)
private val DotBlue = Color(0xFF5B8DEF)
private val DotGray = Color(0xFFB4C2BA)
internal val WarnBg = Color(0xFFFFF1D6)
internal val WarnFg = Color(0xFF8A5300)

object FoodDetailTags {
    const val BACK = "foodDetailBack"
    const val CONTENT = "foodDetailContent"
    const val ERROR = "foodDetailError"
    const val QUANTITY = "foodDetailQuantity"
    const val EXPIRY_CHIP = "foodDetailExpiryChip"
    const val READ_ONLY_BANNER = "foodDetailReadOnly"
    const val TAB_INFO = "foodDetailTabInfo"
    const val HISTORY = "foodDetailHistory"
    const val STOCK_BUTTON = "foodDetailStockButton"
    const val RECOUNT_BUTTON = "foodDetailRecountButton"
    const val DISCARD_BUTTON = "foodDetailDiscardButton"
    const val SHEET_CONFIRM = "foodDetailSheetConfirm"
    const val SHEET_INPUT = "foodDetailSheetInput"
    const val SHEET_ERROR = "foodDetailSheetError"
    const val DISCARD_DIALOG_CONFIRM = "foodDetailDiscardDialogConfirm"
    const val INPUT_ERROR = "foodDetailInputError"
    const val RECOUNT_ZERO_HINT = "foodDetailRecountZeroHint"

    fun edit(sheet: FoodSheet): String = "foodDetailEdit_${sheet.name.lowercase()}"
}
