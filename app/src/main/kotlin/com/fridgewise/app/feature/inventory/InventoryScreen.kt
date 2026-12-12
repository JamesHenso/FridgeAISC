package com.fridgewise.app.feature.inventory

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.isReducedMotionEnabled
import com.fridgewise.app.feature.ingredient.resolveIngredientArtwork
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.InventorySummary
import com.fridgewise.app.navigation.LocalMainBottomBarPadding
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val STATUS_CARD_HEIGHT = 162.dp
private val EXPIRY_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val EXPIRY_RIBBON_SHAPE =
    RoundedCornerShape(topStart = 6.dp, topEnd = 10.dp, bottomEnd = 10.dp, bottomStart = 0.dp)

internal val ExpiryRibbonTierKey = SemanticsPropertyKey<ExpiryRibbonTier?>("ExpiryRibbonTier")
internal val ExpiryShakeActiveKey = SemanticsPropertyKey<Boolean>("ExpiryShakeActive")

internal enum class ExpiryRibbonTier {
    YELLOW,
    ORANGE,
    RED_URGENT,
    RED_EXPIRED,
}

@Immutable
internal data class ExpiryRibbonSpec(
    val tier: ExpiryRibbonTier,
    val label: String,
    val palette: ExpiryRibbonPalette,
    val shouldShake: Boolean,
)

internal fun resolveExpiryRibbon(
    expiryDate: LocalDate?,
    today: LocalDate,
): ExpiryRibbonSpec? {
    if (expiryDate == null) return null
    val daysLeft = ChronoUnit.DAYS.between(today, expiryDate)
    return when {
        daysLeft > 7L -> {
            null
        }

        daysLeft in 4L..7L -> {
            ExpiryRibbonSpec(
                tier = ExpiryRibbonTier.YELLOW,
                label = "Hết hạn trong $daysLeft ngày",
                palette = InventoryUiTokens.ExpiryRibbonYellow,
                shouldShake = false,
            )
        }

        daysLeft in 2L..3L -> {
            ExpiryRibbonSpec(
                tier = ExpiryRibbonTier.ORANGE,
                label = "Hết hạn trong $daysLeft ngày",
                palette = InventoryUiTokens.ExpiryRibbonOrange,
                shouldShake = false,
            )
        }

        daysLeft == 1L -> {
            ExpiryRibbonSpec(
                tier = ExpiryRibbonTier.RED_URGENT,
                label = "Hết hạn trong 1 ngày",
                palette = InventoryUiTokens.ExpiryRibbonRedUrgent,
                shouldShake = true,
            )
        }

        daysLeft == 0L -> {
            ExpiryRibbonSpec(
                tier = ExpiryRibbonTier.RED_URGENT,
                label = "Hết hạn hôm nay",
                palette = InventoryUiTokens.ExpiryRibbonRedUrgent,
                shouldShake = true,
            )
        }

        else -> {
            ExpiryRibbonSpec(
                tier = ExpiryRibbonTier.RED_EXPIRED,
                label = "Đã quá hạn",
                palette = InventoryUiTokens.ExpiryRibbonRedExpired,
                shouldShake = false,
            )
        }
    }
}

@Composable
fun InventoryRoute(
    onOpenFridgeManagement: () -> Unit = {},
    onSignInAgain: () -> Unit = {},
    onOpenFood: (String) -> Unit = {},
    onOpenIngredientCatalog: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = onOpenFridgeManagement,
    viewModel: InventoryViewModel = hiltViewModel(),
) {
    // Also covers D10 of F23: returning from the lot detail resumes this screen and reloads the list.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val manualFood by viewModel.manualFood.collectAsStateWithLifecycle()
    InventoryScreen(
        state = state,
        onRefresh = viewModel::refresh,
        onFilterSelected = viewModel::selectFilter,
        onQueryChange = viewModel::onQueryChange,
        onCategorySelected = viewModel::selectCategory,
        onOpenFridgeManagement = onOpenFridgeManagement,
        onSignInAgain = onSignInAgain,
        onOpenFood = onOpenFood,
        onOpenIngredientCatalog = onOpenIngredientCatalog,
        onAddFood = viewModel::openManualFood,
        onOpenSettings = onOpenSettings,
    )
    manualFood?.let { form ->
        ManualFoodDialog(
            form = form,
            onChange = viewModel::updateManualFood,
            onSave = viewModel::saveManualFood,
            onClose = viewModel::closeManualFood,
            onSignInAgain = {
                viewModel.closeManualFood()
                onSignInAgain()
            },
        )
    }
}

@Composable
fun InventoryScreen(
    state: InventoryUiState,
    onRefresh: () -> Unit,
    onFilterSelected: (InventoryFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onCategorySelected: (String?) -> Unit = {},
    onOpenFridgeManagement: () -> Unit = {},
    onSignInAgain: () -> Unit = {},
    onOpenFood: (String) -> Unit = {},
    onOpenIngredientCatalog: (() -> Unit)? = null,
    onAddFood: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = onOpenFridgeManagement,
) {
    when (state) {
        InventoryUiState.Loading -> {
            Box(Modifier.fillMaxSize().background(InventoryUiTokens.PageCanvas)) {
                LoadingState()
            }
        }

        InventoryUiState.EmptyNoFridges -> {
            Column(
                modifier = Modifier.fillMaxSize().background(InventoryUiTokens.PageCanvas).padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyState("Bạn chưa có tủ nào", "Tạo hoặc tham gia một tủ để bắt đầu quản lý thực phẩm.")
                Button(onClick = onOpenFridgeManagement) {
                    Text("Quản lý tủ")
                }
            }
        }

        is InventoryUiState.Error -> {
            Box(Modifier.fillMaxSize().background(InventoryUiTokens.PageCanvas).padding(horizontal = 18.dp)) {
                ErrorState(
                    message = state.message,
                    retry = if (state.requiresSignIn) onSignInAgain else onRefresh,
                    actionLabel = if (state.requiresSignIn) "Đăng nhập lại" else "Thử lại",
                )
            }
        }

        is InventoryUiState.Content -> {
            InventoryContentList(
                state = state,
                onRefresh = onRefresh,
                onFilterSelected = onFilterSelected,
                onQueryChange = onQueryChange,
                onCategorySelected = onCategorySelected,
                onOpenFood = onOpenFood,
                onOpenIngredientCatalog = onOpenIngredientCatalog,
                onAddFood = onAddFood,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun InventoryContentList(
    state: InventoryUiState.Content,
    onRefresh: () -> Unit,
    onFilterSelected: (InventoryFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onCategorySelected: (String?) -> Unit,
    onOpenFood: (String) -> Unit,
    onOpenIngredientCatalog: (() -> Unit)?,
    onAddFood: (() -> Unit)?,
    onOpenSettings: () -> Unit,
) {
    val summary = state.dashboard.summary
    val filters = InventoryFilter.entries
    val selectedIndex = filters.indexOf(state.filter).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = selectedIndex, pageCount = { filters.size })
    val currentFilter by rememberUpdatedState(state.filter)
    val currentOnFilterSelected by rememberUpdatedState(onFilterSelected)
    val foodRows = remember(state.filteredFoods) { state.filteredFoods.chunked(2) }

    LaunchedEffect(state.filter) {
        val targetPage = filters.indexOf(state.filter).coerceAtLeast(0)
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val pageFilter = filters[page]
                if (pageFilter != currentFilter) {
                    currentOnFilterSelected(pageFilter)
                }
            }
    }

    val bottomBarPadding = LocalMainBottomBarPadding.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(InventoryUiTokens.PageCanvas).testTag("inventoryList"),
        contentPadding = PaddingValues(bottom = 24.dp + bottomBarPadding),
    ) {
        item(key = "header_carousel") {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val cardPx = STATUS_CARD_HEIGHT.toPx()
                            val curveEdgeY = (size.height - cardPx * 0.52f).coerceAtLeast(0f)
                            val curveCenterY = (curveEdgeY + 22.dp.toPx()).coerceAtMost(size.height)
                            val headerPath =
                                Path().apply {
                                    moveTo(0f, 0f)
                                    lineTo(size.width, 0f)
                                    lineTo(size.width, curveEdgeY)
                                    quadraticTo(size.width * 0.5f, curveCenterY, 0f, curveEdgeY)
                                    close()
                                }
                            drawPath(
                                path = headerPath,
                                brush =
                                    Brush.verticalGradient(
                                        colors =
                                            listOf(
                                                InventoryUiTokens.HeaderBgTop,
                                                InventoryUiTokens.HeaderBgBottom,
                                            ),
                                        startY = 0f,
                                        endY = curveCenterY,
                                    ),
                            )
                        },
            ) {
                InventorySearchHeaderRow(
                    query = state.query,
                    hasAttentionBadge = summary.useToday > 0 || summary.expired > 0,
                    onQueryChange = onQueryChange,
                    onOpenSettings = onOpenSettings,
                    onNotificationClick = {
                        val urgentFilter =
                            when {
                                summary.useToday > 0 -> InventoryFilter.USE_TODAY
                                summary.expired > 0 -> InventoryFilter.EXPIRED
                                else -> null
                            }
                        urgentFilter?.let(onFilterSelected)
                    },
                )
                Spacer(Modifier.height(4.dp))
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val filter = filters[page]
                    InventoryStatusCard(
                        filter = filter,
                        summary = summary,
                        onClick = { onFilterSelected(filter) },
                    )
                }
            }
        }

        item(key = "carousel_indicator") {
            CarouselPaginationIndicator(
                pageCount = filters.size,
                currentPage = pagerState.currentPage,
                modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 4.dp),
            )
        }

        if (state.categories.isNotEmpty()) {
            item(key = "categories_section") {
                InventoryCategoriesSection(
                    categories = state.categories,
                    selectedCategory = state.selectedCategory,
                    onCategorySelected = onCategorySelected,
                )
            }
        }

        if (onOpenIngredientCatalog != null || (state.dashboard.fridge.canAddFood && onAddFood != null)) {
            item(key = "actions_section") {
                InventoryActionsRow(
                    showCatalog = onOpenIngredientCatalog != null,
                    onOpenIngredientCatalog = onOpenIngredientCatalog,
                    showAddFood = state.dashboard.fridge.canAddFood && onAddFood != null,
                    onAddFood = onAddFood,
                )
            }
        }

        state.errorMessage?.let { errorMsg ->
            item(key = "error_banner") {
                Text(
                    text = errorMsg,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }
        }

        when {
            summary.total == 0 -> {
                item(key = "empty_fridge") {
                    EmptyState(
                        "Tủ này chưa có thực phẩm",
                        "Thêm món để theo dõi số lượng và hạn sử dụng.",
                        Modifier.padding(horizontal = 18.dp),
                    )
                }
            }

            state.filteredFoods.isEmpty() -> {
                item(key = "empty_filtered") {
                    EmptyState(
                        "Không tìm thấy thực phẩm phù hợp",
                        "Thử xóa từ khóa hoặc chọn nhóm khác.",
                        Modifier.padding(horizontal = 18.dp),
                    )
                }
            }

            else -> {
                items(foodRows, key = { row -> row.joinToString("_") { it.id } }) { row ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        InventoryFoodGridCard(
                            food = row[0],
                            today = summary.asOfDate,
                            thresholdDays = summary.thresholdDays,
                            onClick = { onOpenFood(row[0].id) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        if (row.size > 1) {
                            InventoryFoodGridCard(
                                food = row[1],
                                today = summary.asOfDate,
                                thresholdDays = summary.thresholdDays,
                                onClick = { onOpenFood(row[1].id) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item(key = "refresh_footer") {
            if (state.isRefreshing) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                }
            } else {
                TextButton(
                    onClick = onRefresh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                ) {
                    Text("Làm mới")
                }
            }
        }
    }
}

@Composable
private fun InventorySearchHeaderRow(
    query: String,
    hasAttentionBadge: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onNotificationClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(15.dp),
            color = InventoryUiTokens.SearchSurface,
            border = BorderStroke(1.dp, InventoryUiTokens.SearchBorder),
            modifier = Modifier.weight(1f).heightIn(min = 46.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_recipe_search),
                    contentDescription = null,
                    tint = InventoryUiTokens.SearchIconInk,
                    modifier = Modifier.size(18.dp),
                )
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle =
                        MaterialTheme.typography.bodyMedium.copy(
                            color = InventoryUiTokens.SearchTextInk,
                        ),
                    cursorBrush = SolidColor(InventoryUiTokens.BrandEmerald),
                    modifier = Modifier.weight(1f).padding(start = 9.dp).testTag("inventorySearchInput"),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = "Tìm thực phẩm trong tủ...",
                                color = InventoryUiTokens.SearchPlaceholderInk,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    },
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Xóa nội dung tìm kiếm",
                            tint = InventoryUiTokens.SearchIconInk,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(4.dp))

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_inventory_settings),
                contentDescription = "Cài đặt",
                tint = InventoryUiTokens.HeaderIconTint,
                modifier = Modifier.size(23.dp),
            )
        }

        Box(contentAlignment = Alignment.Center) {
            IconButton(
                onClick = onNotificationClick,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_inventory_notification),
                    contentDescription = "Thông báo",
                    tint = InventoryUiTokens.HeaderIconTint,
                    modifier = Modifier.size(23.dp),
                )
            }
            if (hasAttentionBadge) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 9.dp, end = 9.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(InventoryUiTokens.NotificationBadge)
                            .border(1.5.dp, InventoryUiTokens.NotificationBadgeBorder, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun InventoryStatusCard(
    filter: InventoryFilter,
    summary: InventorySummary,
    onClick: () -> Unit,
) {
    val palette = InventoryUiTokens.statusCardPalette(filter)
    val count = filter.countFrom(summary)
    val shape = RoundedCornerShape(20.dp)

    Card(
        onClick = onClick,
        shape = shape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(STATUS_CARD_HEIGHT)
                .testTag("inventorySummary_${filter.name.lowercase()}"),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(palette.bgGradientStart, palette.bgGradientEnd),
                        ),
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 26.dp)
                        .size(196.dp)
                        .clip(CircleShape)
                        .background(palette.spotlightCircle),
            )

            Image(
                painter = painterResource(filter.cardArtworkRes()),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp, top = 8.dp, bottom = 6.dp)
                        .fillMaxHeight()
                        .fillMaxWidth(0.45f),
            )

            Column(
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.58f)
                        .fillMaxHeight()
                        .padding(start = 18.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = filter.cardTitle(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Text(
                            text = count.toString(),
                            fontSize = 34.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.valueColor,
                        )
                        Text(
                            text = "món",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.valueColor,
                            modifier = Modifier.padding(start = 5.dp, bottom = 4.dp),
                        )
                    }
                    Text(
                        text = filter.cardSubtitle(summary.thresholdDays),
                        fontSize = 12.sp,
                        color = palette.subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                Surface(
                    onClick = onClick,
                    shape = RoundedCornerShape(50),
                    color = palette.ctaBg,
                ) {
                    Text(
                        text = "Xem ngay",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ctaFg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CarouselPaginationIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (selected) 24.dp else 6.dp,
                label = "InventoryIndicatorWidth",
            )
            Box(
                modifier =
                    Modifier
                        .height(6.dp)
                        .width(width)
                        .clip(CircleShape)
                        .background(
                            if (selected) InventoryUiTokens.IndicatorActive else InventoryUiTokens.IndicatorInactive,
                        ),
            )
        }
    }
}

@Composable
private fun InventoryCategoriesSection(
    categories: List<InventoryCategoryItem>,
    selectedCategory: String?,
    onCategorySelected: (String?) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Danh mục",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = InventoryUiTokens.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            if (selectedCategory != null) {
                Text(
                    text = "Bỏ lọc",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InventoryUiTokens.BrandEmerald,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCategorySelected(null) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(categories, key = { it.name }) { item ->
                val isSelected = selectedCategory == item.name
                val representative = item.representativeFood
                val fallbackPainter =
                    painterResource(
                        resolveIngredientArtwork(
                            name = representative.name,
                            imageAsset = representative.imageAsset,
                            category = representative.category,
                        ),
                    )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onCategorySelected(item.name) }
                            .testTag("inventoryCategory_${item.name}"),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color =
                            if (isSelected) {
                                InventoryUiTokens.CategoryTileSelectedBg
                            } else {
                                InventoryUiTokens.CategoryTileBg
                            },
                        border =
                            BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color =
                                    if (isSelected) {
                                        InventoryUiTokens.CategoryTileSelectedBorder
                                    } else {
                                        InventoryUiTokens.CategoryTileBorder
                                    },
                            ),
                        modifier = Modifier.size(64.dp),
                    ) {
                        AsyncImage(
                            model = representative.imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            placeholder = fallbackPainter,
                            fallback = fallbackPainter,
                            error = fallbackPainter,
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                        )
                    }
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) InventoryUiTokens.EmeraldDeep else InventoryUiTokens.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryActionsRow(
    showCatalog: Boolean,
    onOpenIngredientCatalog: (() -> Unit)?,
    showAddFood: Boolean,
    onAddFood: (() -> Unit)?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCatalog && onOpenIngredientCatalog != null) {
            Surface(
                onClick = onOpenIngredientCatalog,
                shape = RoundedCornerShape(14.dp),
                color = InventoryUiTokens.CategoryTileBg,
                border = BorderStroke(1.dp, InventoryUiTokens.CategoryTileBorder),
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_recipe_categories_list),
                        contentDescription = null,
                        tint = InventoryUiTokens.EmeraldDeep,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Danh mục nguyên liệu",
                        color = InventoryUiTokens.EmeraldDeep,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showAddFood && onAddFood != null) {
            Surface(
                onClick = onAddFood,
                shape = RoundedCornerShape(14.dp),
                color = InventoryUiTokens.HeaderBgBottom,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_cart_plus),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.manual_food_title),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryFoodGridCard(
    food: InventoryFood,
    today: LocalDate,
    thresholdDays: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fallbackPainter =
        painterResource(
            resolveIngredientArtwork(
                name = food.name,
                imageAsset = food.imageAsset,
                category = food.category,
            ),
        )
    val expiryLabel =
        food.expiryDate?.format(EXPIRY_DATE_FORMATTER)?.let { "HSD: $it" } ?: "Không có hạn"
    val (badgeBg, badgeFg) = expiryBadgeColors(food.expiryDate, today, thresholdDays)
    val ribbon = remember(food.expiryDate, today) { resolveExpiryRibbon(food.expiryDate, today) }
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val shouldAnimateShake = ribbon?.shouldShake == true && !reducedMotion

    val (shakeRotation, shakeTranslationX) =
        if (shouldAnimateShake) {
            val transition = rememberInfiniteTransition(label = "expiryCardShake_${food.id}")
            val rotation by
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 0f,
                    animationSpec =
                        infiniteRepeatable(
                            animation =
                                keyframes {
                                    durationMillis = 1800
                                    0f at 0
                                    (-1.2f) at 75
                                    1.2f at 150
                                    (-1.0f) at 225
                                    1.0f at 300
                                    (-0.5f) at 375
                                    0f at 450
                                    0f at 1800
                                },
                        ),
                    label = "shakeRotation",
                )
            val translationDp by
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 0f,
                    animationSpec =
                        infiniteRepeatable(
                            animation =
                                keyframes {
                                    durationMillis = 1800
                                    0f at 0
                                    (-2f) at 75
                                    2f at 150
                                    (-1.5f) at 225
                                    1.5f at 300
                                    (-0.75f) at 375
                                    0f at 450
                                    0f at 1800
                                },
                        ),
                    label = "shakeTranslationX",
                )
            rotation to translationDp
        } else {
            0f to 0f
        }

    val cardBorder =
        ribbon?.palette?.cardBorder?.let { BorderStroke(1.5.dp, it) }
            ?: BorderStroke(1.dp, InventoryUiTokens.CardBorder)

    Box(
        modifier =
            modifier.graphicsLayer {
                if (shouldAnimateShake) {
                    rotationZ = shakeRotation
                    translationX = shakeTranslationX.dp.toPx()
                }
            },
    ) {
        Card(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = InventoryUiTokens.CardSurface),
            border = cardBorder,
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag("inventoryFood_${food.id}")
                    .semantics {
                        this[ExpiryRibbonTierKey] = ribbon?.tier
                        this[ExpiryShakeActiveKey] = shouldAnimateShake
                    },
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = if (ribbon != null) 18.dp else 0.dp)
                            .height(104.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = food.imageUrl,
                        contentDescription = food.name,
                        contentScale = ContentScale.Fit,
                        placeholder = fallbackPainter,
                        fallback = fallbackPainter,
                        error = fallbackPainter,
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                    )
                }
                Text(
                    text = food.name,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = InventoryUiTokens.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = "${food.quantity.formatQuantity()} ${food.unit}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = InventoryUiTokens.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                ) {
                    Text(
                        text = expiryLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (ribbon != null) {
            ExpiryRibbon(
                spec = ribbon,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .zIndex(1f)
                        .padding(top = 10.dp, end = 8.dp)
                        .offset(x = (-4).dp)
                        .testTag("expiryRibbon_${food.id}"),
            )
        }
    }
}

@Composable
private fun ExpiryRibbon(
    spec: ExpiryRibbonSpec,
    modifier: Modifier = Modifier,
) {
    val palette = spec.palette
    Box(
        modifier =
            modifier
                .drawBehind {
                    val foldPx = 4.dp.toPx()
                    val path =
                        Path().apply {
                            moveTo(0f, size.height)
                            lineTo(foldPx, size.height)
                            lineTo(foldPx, size.height + foldPx)
                            close()
                        }
                    drawPath(path = path, color = palette.fold)
                }.background(color = palette.bg, shape = EXPIRY_RIBBON_SHAPE),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = palette.fg,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = spec.label,
                color = palette.fg,
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun expiryBadgeColors(
    expiryDate: LocalDate?,
    today: LocalDate,
    thresholdDays: Int,
): Pair<Color, Color> =
    when {
        expiryDate == null -> {
            Color(0xFFF1F5F2) to InventoryUiTokens.InkMuted
        }

        expiryDate.isBefore(today) -> {
            InventoryUiTokens.CleanOutCard.ctaBg to InventoryUiTokens.CleanOutCard.ctaFg
        }

        expiryDate == today -> {
            InventoryUiTokens.UseTodayCard.ctaBg to InventoryUiTokens.UseTodayCard.ctaFg
        }

        !expiryDate.isAfter(today.plusDays(thresholdDays.toLong())) -> {
            InventoryUiTokens.UseSoonCard.ctaBg to InventoryUiTokens.UseSoonCard.ctaFg
        }

        else -> {
            InventoryUiTokens.CategoryTileBg to InventoryUiTokens.EmeraldDeep
        }
    }

@Composable
private fun LoadingState() {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text("Đang tải thực phẩm…", modifier = Modifier.padding(top = 12.dp), color = InventoryUiTokens.InkMuted)
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = InventoryUiTokens.InkPrimary,
        )
        Text(
            message,
            modifier = Modifier.padding(top = 6.dp),
            color = InventoryUiTokens.InkMuted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorState(
    message: String,
    retry: () -> Unit,
    actionLabel: String,
) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error)
        Button(onClick = retry, modifier = Modifier.padding(top = 12.dp)) { Text(actionLabel) }
    }
}

private fun InventoryFilter.countFrom(summary: InventorySummary): Int =
    when (this) {
        InventoryFilter.STOCK_OK -> summary.stockOk
        InventoryFilter.USE_TODAY -> summary.useToday
        InventoryFilter.EXPIRING_SOON -> summary.expiringSoon
        InventoryFilter.EXPIRED -> summary.expired
    }

private fun InventoryFilter.cardTitle(): String =
    when (this) {
        InventoryFilter.STOCK_OK -> "Trong tủ"
        InventoryFilter.USE_TODAY -> "Dùng hôm nay"
        InventoryFilter.EXPIRING_SOON -> "Dùng sớm"
        InventoryFilter.EXPIRED -> "Cần dọn"
    }

private fun InventoryFilter.cardSubtitle(thresholdDays: Int): String =
    when (this) {
        InventoryFilter.STOCK_OK -> "Thực phẩm còn tươi tốt"
        InventoryFilter.USE_TODAY -> "Ưu tiên chế biến ngay"
        InventoryFilter.EXPIRING_SOON -> "Hết hạn trong $thresholdDays ngày tới"
        InventoryFilter.EXPIRED -> "Đã quá hạn, nên kiểm tra"
    }

@DrawableRes
private fun InventoryFilter.cardArtworkRes(): Int =
    when (this) {
        InventoryFilter.STOCK_OK -> R.drawable.card_inventory_in_stock
        InventoryFilter.USE_TODAY -> R.drawable.card_inventory_use_today
        InventoryFilter.EXPIRING_SOON -> R.drawable.card_inventory_use_soon
        InventoryFilter.EXPIRED -> R.drawable.card_inventory_clean_out
    }

private fun Double.formatQuantity(): String =
    if (this % 1.0 == 0.0) {
        toLong().toString()
    } else {
        toString().trimEnd('0').trimEnd('.')
    }
