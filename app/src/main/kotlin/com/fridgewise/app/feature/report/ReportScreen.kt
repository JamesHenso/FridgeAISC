package com.fridgewise.app.feature.report

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.isReducedMotionEnabled
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.report.domain.CategoryBreakdownItem
import com.fridgewise.app.feature.report.domain.CategoryPurchaseItem
import com.fridgewise.app.feature.report.domain.FridgeReport
import com.fridgewise.app.feature.report.domain.PreviousPeriodTotals
import com.fridgewise.app.feature.report.domain.RecentWasteItem
import com.fridgewise.app.feature.report.domain.ReportBucketUnit
import com.fridgewise.app.feature.report.domain.ReportCategoryMode
import com.fridgewise.app.feature.report.domain.ReportLotSummary
import com.fridgewise.app.feature.report.domain.ReportPeriod
import com.fridgewise.app.feature.report.domain.ReportTimeBucket
import com.fridgewise.app.feature.report.domain.WasteCategoryBreakdownItem
import com.fridgewise.app.feature.report.domain.WasteHealthLevel
import com.fridgewise.app.feature.report.domain.WasteSource
import com.fridgewise.app.navigation.LocalMainBottomBarPadding
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseErrorState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import java.time.Instant
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

private val ReportCardShape = RoundedCornerShape(24.dp)

@Composable
fun ReportRoute(
    onOpenFridgeManagement: () -> Unit,
    onOpenFood: (String) -> Unit,
    onSignInAgain: () -> Unit,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh(isPullToRefresh = false)
    }

    ReportScreen(
        state = state,
        onRefresh = { viewModel.refresh(isPullToRefresh = true) },
        onRetry = { viewModel.refresh(isPullToRefresh = false) },
        onSelectPeriod = viewModel::selectPeriod,
        onSelectCategoryMode = viewModel::selectCategoryMode,
        onSelectBucket = viewModel::selectBucket,
        onSelectCategory = viewModel::selectCategory,
        onOpenFridgeManagement = onOpenFridgeManagement,
        onOpenFood = onOpenFood,
        onSignInAgain = onSignInAgain,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    state: ReportUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSelectPeriod: (ReportPeriod) -> Unit,
    onSelectCategoryMode: (ReportCategoryMode) -> Unit,
    onSelectBucket: (Int) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onOpenFridgeManagement: () -> Unit,
    onOpenFood: (String) -> Unit,
    onSignInAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomPadding = LocalMainBottomBarPadding.current + 24.dp

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(ReportUiTokens.CanvasBg),
    ) {
        when (state) {
            ReportUiState.Loading -> {
                FridgeWiseLoadingState(
                    message = stringResource(R.string.report_loading_message),
                    modifier = Modifier.padding(bottom = bottomPadding),
                )
            }

            ReportUiState.EmptyNoFridges -> {
                FridgeWiseEmptyState(
                    title = stringResource(R.string.report_empty_no_fridges_title),
                    message = stringResource(R.string.report_empty_no_fridges_message),
                    actionLabel = stringResource(R.string.report_empty_no_fridges_action),
                    onAction = onOpenFridgeManagement,
                    modifier = Modifier.padding(bottom = bottomPadding),
                )
            }

            is ReportUiState.Error -> {
                if (state.requiresSignIn) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp).padding(bottom = bottomPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ReportSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(20.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.state_error_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ReportUiTokens.PillDangerText,
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ReportUiTokens.TextSecondary,
                                )
                                Button(
                                    onClick = onSignInAgain,
                                    shape = CircleShape,
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = ReportUiTokens.PrimaryGreen,
                                            contentColor = Color.White,
                                        ),
                                ) {
                                    Text(stringResource(R.string.report_sign_in_again))
                                }
                            }
                        }
                    }
                } else {
                    FridgeWiseErrorState(
                        message = state.message,
                        onRetry = onRetry,
                        modifier = Modifier.padding(bottom = bottomPadding),
                    )
                }
            }

            is ReportUiState.Content -> {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding =
                            PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = bottomPadding,
                            ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(key = "header") {
                            ReportFilterHeader(
                                report = state.report,
                                selectedPeriod = state.selectedPeriod,
                                isPeriodLoading = state.isPeriodLoading,
                                onOpenFridgeManagement = onOpenFridgeManagement,
                                onSelectPeriod = onSelectPeriod,
                            )
                        }

                        if (state.errorMessage != null) {
                            item(key = "error_banner") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ReportUiTokens.PillDangerBg,
                                    border = BorderStroke(0.5.dp, ReportUiTokens.PillDangerText.copy(alpha = 0.2f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = ReportUiTokens.PillDangerText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = state.errorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ReportUiTokens.PillDangerText,
                                        )
                                    }
                                }
                            }
                        }

                        if (!state.report.hasAnyActivity) {
                            item(key = "empty_period") {
                                val isFiltered = state.selectedPeriod != ReportPeriod.ALL
                                FridgeWiseEmptyState(
                                    title =
                                        stringResource(
                                            if (isFiltered) {
                                                R.string.report_empty_period_title
                                            } else {
                                                R.string.report_empty_all_title
                                            },
                                        ),
                                    message =
                                        stringResource(
                                            if (isFiltered) {
                                                R.string.report_empty_period_message
                                            } else {
                                                R.string.report_empty_all_message
                                            },
                                        ),
                                    actionLabel =
                                        if (isFiltered) stringResource(R.string.report_empty_period_action) else null,
                                    onAction = if (isFiltered) ({ onSelectPeriod(ReportPeriod.ALL) }) else null,
                                    modifier = Modifier.heightIn(min = 320.dp),
                                )
                            }
                        } else {
                            item(key = "kpi_cards") {
                                ReportKpiSection(report = state.report)
                            }

                            item(key = "waste_gauge") {
                                WasteGaugeCard(
                                    report = state.report,
                                    periodLabel = periodLabel(state.selectedPeriod),
                                )
                            }

                            if (state.report.timeSeries.isNotEmpty()) {
                                item(key = "trend_chart") {
                                    SpendingTrendCard(
                                        report = state.report,
                                        selectedBucketIndex = state.selectedBucketIndex,
                                        onSelectBucket = onSelectBucket,
                                    )
                                }
                            }

                            item(key = "category_breakdown") {
                                CategoryBreakdownCard(
                                    report = state.report,
                                    mode = state.selectedCategoryMode,
                                    selectedCategoryName = state.selectedCategoryName,
                                    onSelectMode = onSelectCategoryMode,
                                    onSelectCategory = onSelectCategory,
                                    onOpenFood = onOpenFood,
                                )
                            }

                            item(key = "efficiency_summary") {
                                EfficiencySummaryCard(report = state.report)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating white dashboard card with soft ambient/spot shadow and ultra-thin hairline border.
 */
@Composable
private fun ReportSurfaceCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = ReportCardShape,
        color = ReportUiTokens.CardSurface,
        border = BorderStroke(0.5.dp, ReportUiTokens.CardBorder),
        modifier =
            modifier.shadow(
                elevation = 10.dp,
                shape = ReportCardShape,
                ambientColor = ReportUiTokens.CardShadowAmbient,
                spotColor = ReportUiTokens.CardShadowSpot,
                clip = false,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Clarity-style Sliding Pill Segmented Control with smooth animated green indicator pill.
 * Guarantees >= 48dp accessible touch target height on every segment.
 */
@Composable
private fun <T> SlidingPillSegmentedControl(
    items: List<T>,
    selectedItem: T,
    itemLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)

    Surface(
        shape = CircleShape,
        color = ReportUiTokens.SoftGreenTrack,
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(4.dp),
        ) {
            val segmentWidth = maxWidth / items.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec =
                    if (skipAnimation) {
                        tween(0)
                    } else {
                        tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    },
                label = "SlidingPillOffset",
            )

            // Sliding active green pill
            Box(
                modifier =
                    Modifier
                        .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                        .width(segmentWidth)
                        .height(40.dp)
                        .shadow(
                            elevation = 4.dp,
                            shape = CircleShape,
                            ambientColor = ReportUiTokens.PrimaryGreen.copy(alpha = 0.25f),
                            spotColor = ReportUiTokens.PrimaryGreen.copy(alpha = 0.25f),
                            clip = false,
                        ).clip(CircleShape)
                        .background(ReportUiTokens.PrimaryGreen),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { item ->
                    val isSelected = item == selectedItem
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White else ReportUiTokens.TextInactiveTab,
                        animationSpec = if (skipAnimation) tween(0) else tween(durationMillis = 200),
                        label = "SlidingPillText",
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onSelect(item) },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = itemLabel(item),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportFilterHeader(
    report: FridgeReport,
    selectedPeriod: ReportPeriod,
    isPeriodLoading: Boolean,
    onOpenFridgeManagement: () -> Unit,
    onSelectPeriod: (ReportPeriod) -> Unit,
) {
    val fridgeChipCd = stringResource(R.string.report_header_change_fridge_cd, report.fridge.name)
    val hasExpiredLots = report.lotSummary.expiredActiveLots > 0

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = CircleShape,
                color = ReportUiTokens.CardSurface,
                border = BorderStroke(0.5.dp, ReportUiTokens.CardBorder),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .shadow(
                            elevation = 6.dp,
                            shape = CircleShape,
                            ambientColor = ReportUiTokens.CardShadowAmbient,
                            spotColor = ReportUiTokens.CardShadowSpot,
                            clip = false,
                        ).clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenFridgeManagement)
                        .semantics { contentDescription = fridgeChipCd },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fridge_kitchen),
                        contentDescription = null,
                        tint = ReportUiTokens.PrimaryGreen,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = report.fridge.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = ReportUiTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_fridge_chevron_down),
                        contentDescription = null,
                        tint = ReportUiTokens.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                shape = CircleShape,
                color = if (hasExpiredLots) ReportUiTokens.PillDangerBg else ReportUiTokens.PillNeutralBg,
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.report_header_lots_summary,
                            report.lotSummary.totalActiveLots,
                            report.lotSummary.expiredActiveLots,
                        ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = if (hasExpiredLots) ReportUiTokens.PillDangerText else ReportUiTokens.PillNeutralText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Sliding Pill Period Selector (Template 1)
        SlidingPillSegmentedControl(
            items = ReportPeriod.entries,
            selectedItem = selectedPeriod,
            itemLabel = { periodLabel(it) },
            onSelect = onSelectPeriod,
        )

        if (isPeriodLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(CircleShape),
                color = ReportUiTokens.PrimaryGreen,
                trackColor = ReportUiTokens.SoftGreenTrack,
            )
        }
    }
}

@Composable
private fun ReportKpiSection(report: FridgeReport) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Card 1: Purchase Cost + Smooth Area Sparkline (Template 1 & 2)
        ReportSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.report_kpi_purchase_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReportUiTokens.TextSecondary,
                        )
                        Text(
                            text = formatVnd(report.totalPurchasedVnd),
                            style =
                                MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                            color = ReportUiTokens.TextPrimary,
                        )
                    }

                    report.purchaseDeltaPercent?.let { delta ->
                        val sign = if (delta > 0) "+" else ""
                        val pillBg =
                            if (delta <= 0) ReportUiTokens.PillPositiveBg else ReportUiTokens.PillDangerBg
                        val pillText =
                            if (delta <= 0) ReportUiTokens.PillPositiveText else ReportUiTokens.PillDangerText
                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                        ) {
                            Text(
                                text = stringResource(R.string.report_kpi_delta_vs_prev, "$sign$delta%"),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = pillText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                if (report.timeSeries.size >= 2) {
                    SpendingSparklineChart(
                        values = report.timeSeries.map { it.purchasedVnd },
                    )
                }

                HorizontalDivider(thickness = 0.5.dp, color = ReportUiTokens.DividerHairline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PastelIconTile(
                        icon = Icons.Rounded.ShoppingCart,
                        tint = ReportUiTokens.PrimaryGreen,
                        background = ReportUiTokens.SoftGreenBg,
                    )
                    val topCat = report.topPurchasedCategory
                    Text(
                        text =
                            if (topCat != null) {
                                stringResource(R.string.report_kpi_purchase_top_category, topCat.category)
                            } else {
                                stringResource(R.string.report_kpi_purchase_no_category)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReportUiTokens.TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (topCat != null) {
                        Text(
                            text = formatVnd(topCat.totalValueVnd),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = ReportUiTokens.TextPrimary,
                        )
                    }
                }
            }
        }

        // Card 2: Missed / Wasted Cost (Discarded + Active Expired)
        ReportSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(18.dp),
        ) {
            val hasWaste = report.totalWastedVnd > 0L
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.report_kpi_waste_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReportUiTokens.TextSecondary,
                        )
                        Text(
                            text = formatVnd(report.totalWastedVnd),
                            style =
                                MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                            color = if (hasWaste) ReportUiTokens.PillDangerText else ReportUiTokens.TextPrimary,
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (hasWaste) ReportUiTokens.PillDangerBg else ReportUiTokens.PillPositiveBg,
                    ) {
                        Text(
                            text =
                                stringResource(
                                    R.string.report_kpi_waste_share,
                                    report.wasteRatePercent.roundToInt(),
                                ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasWaste) ReportUiTokens.PillDangerText else ReportUiTokens.PillPositiveText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = ReportUiTokens.DividerHairline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PastelIconTile(
                        icon = Icons.Rounded.Delete,
                        tint = ReportUiTokens.PillDangerText,
                        background = ReportUiTokens.PillDangerBg,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.report_kpi_waste_breakdown,
                                formatVnd(report.totalDiscardedVnd),
                                formatVnd(report.activeExpiredValueVnd),
                            ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color =
                            if (report.activeExpiredValueVnd > 0L) {
                                ReportUiTokens.PillDangerText
                            } else {
                                ReportUiTokens.TextSecondary
                            },
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun WasteGaugeCard(
    report: FridgeReport,
    periodLabel: String,
) {
    val (healthText, pillBg, pillFg) =
        when (report.wasteHealthLevel) {
            WasteHealthLevel.HEALTHY -> {
                Triple(
                    stringResource(R.string.report_gauge_health_healthy),
                    ReportUiTokens.HealthHealthyBg,
                    ReportUiTokens.HealthHealthyText,
                )
            }

            WasteHealthLevel.WARNING -> {
                Triple(
                    stringResource(R.string.report_gauge_health_warning),
                    ReportUiTokens.HealthWarningBg,
                    ReportUiTokens.HealthWarningText,
                )
            }

            WasteHealthLevel.HIGH -> {
                Triple(
                    stringResource(R.string.report_gauge_health_high),
                    ReportUiTokens.HealthHighBg,
                    ReportUiTokens.HealthHighText,
                )
            }
        }

    ReportSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.report_gauge_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = ReportUiTokens.TextPrimary,
                )
                Surface(
                    shape = CircleShape,
                    color = ReportUiTokens.PillNeutralBg,
                ) {
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = ReportUiTokens.PillNeutralText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            WasteGaugeChart(
                wasteRatePercent = report.wasteRatePercent,
                totalPurchasedVnd = report.totalPurchasedVnd,
                totalWastedVnd = report.totalWastedVnd,
                healthLabel = healthText,
            )

            HorizontalDivider(thickness = 0.5.dp, color = ReportUiTokens.DividerHairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.report_gauge_health_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReportUiTokens.TextSecondary,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = pillBg,
                ) {
                    Text(
                        text = healthText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = pillFg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpendingTrendCard(
    report: FridgeReport,
    selectedBucketIndex: Int,
    onSelectBucket: (Int) -> Unit,
) {
    val buckets = report.timeSeries
    if (buckets.isEmpty()) return
    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    val safeIndex = selectedBucketIndex.coerceIn(0, buckets.lastIndex)
    val activeBucket = buckets[safeIndex]
    val bucketTitle = formatBucketDetailTitle(activeBucket, report.bucketUnit)

    val unitLabel =
        when (report.bucketUnit) {
            ReportBucketUnit.DAY -> stringResource(R.string.report_trend_unit_day)
            ReportBucketUnit.WEEK -> stringResource(R.string.report_trend_unit_week)
            ReportBucketUnit.MONTH -> stringResource(R.string.report_trend_unit_month)
        }

    ReportSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.report_trend_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = ReportUiTokens.TextPrimary,
                )
                Surface(
                    shape = CircleShape,
                    color = ReportUiTokens.PillNeutralBg,
                ) {
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = ReportUiTokens.PillNeutralText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            SpendingTrendBarChart(
                buckets = buckets,
                selectedIndex = safeIndex,
                onSelectBucket = onSelectBucket,
                selectedBucketTitle = bucketTitle,
            )

            HorizontalDivider(thickness = 0.5.dp, color = ReportUiTokens.DividerHairline)

            AnimatedContent(
                targetState = activeBucket to bucketTitle,
                transitionSpec = {
                    val dur = if (skipAnimation) 0 else 180
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "TrendBucketDetail",
            ) { (bucket, title) ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = ReportUiTokens.TextPrimary,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrendLegendPillRow(
                            dotColor = ReportUiTokens.BarPurchased,
                            label = stringResource(R.string.report_trend_purchased),
                            valueText = formatVnd(bucket.purchasedVnd),
                            pillBg = ReportUiTokens.PillPositiveBg,
                            pillFg = ReportUiTokens.PillPositiveText,
                        )
                        TrendLegendPillRow(
                            dotColor = ReportUiTokens.BarConsumed,
                            label = stringResource(R.string.report_trend_consumed),
                            valueText = formatVnd(bucket.consumedVnd),
                            pillBg = ReportUiTokens.PillNeutralBg,
                            pillFg = ReportUiTokens.PillNeutralText,
                        )
                        TrendLegendPillRow(
                            dotColor = ReportUiTokens.BarWastedAlert,
                            label = stringResource(R.string.report_trend_discarded),
                            valueText = formatVnd(bucket.discardedVnd),
                            pillBg = ReportUiTokens.PillDangerBg,
                            pillFg = ReportUiTokens.PillDangerText,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendLegendPillRow(
    dotColor: Color,
    label: String,
    valueText: String,
    pillBg: Color,
    pillFg: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = ReportUiTokens.TextSecondary,
            )
        }
        Surface(
            shape = CircleShape,
            color = pillBg,
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = pillFg,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    report: FridgeReport,
    mode: ReportCategoryMode,
    selectedCategoryName: String?,
    onSelectMode: (ReportCategoryMode) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onOpenFood: (String) -> Unit,
) {
    ReportSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = stringResource(R.string.report_category_title),
                style = MaterialTheme.typography.titleMedium,
                color = ReportUiTokens.TextPrimary,
            )

            // Sliding 2-tab pill switch: Consumed vs Wasted
            SlidingPillSegmentedControl(
                items = listOf(ReportCategoryMode.CONSUMED, ReportCategoryMode.WASTED),
                selectedItem = mode,
                itemLabel = { tabMode ->
                    when (tabMode) {
                        ReportCategoryMode.CONSUMED -> stringResource(R.string.report_category_tab_consumed)
                        ReportCategoryMode.WASTED -> stringResource(R.string.report_category_tab_wasted)
                    }
                },
                onSelect = onSelectMode,
            )

            if (report.hasUnpricedLots) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = ReportUiTokens.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.report_category_unpriced_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = ReportUiTokens.TextSecondary,
                    )
                }
            }

            when (mode) {
                ReportCategoryMode.CONSUMED -> {
                    val items = report.consumedCategories
                    if (items.isEmpty()) {
                        Text(
                            text = stringResource(R.string.report_category_empty_consumed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReportUiTokens.TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        val totalValue = items.sumOf { it.totalValueVnd }
                        val totalLots = items.sumOf { it.lotCount }
                        val useLotFallback = totalValue <= 0L
                        val slices =
                            items.mapIndexed { idx, item ->
                                DonutSlice(
                                    category = item.category,
                                    weight =
                                        if (useLotFallback) {
                                            item.lotCount.toFloat()
                                        } else {
                                            item.totalValueVnd.toFloat()
                                        },
                                    color = ReportUiTokens.colorForCategory(item.category, idx).stroke,
                                )
                            }
                        val centerPrimary =
                            if (useLotFallback) {
                                stringResource(R.string.report_lots_count, totalLots)
                            } else {
                                formatVndCompact(totalValue)
                            }
                        val subtitle = stringResource(R.string.report_category_donut_consumed_label)
                        val pillText = stringResource(R.string.report_category_donut_pill, totalLots, items.size)

                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CategoryDonutChart(
                                slices = slices,
                                selectedCategoryName = selectedCategoryName,
                                centerPrimaryText = centerPrimary,
                                centerSubtitle = subtitle,
                                centerPillText = pillText,
                                contentDescriptionText =
                                    stringResource(
                                        R.string.report_category_donut_cd,
                                        subtitle,
                                        centerPrimary,
                                        totalLots,
                                        items.size,
                                    ),
                                onSelectCategory = { tappedCategory -> onSelectCategory(tappedCategory) },
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items.forEachIndexed { idx, item ->
                                val palette = ReportUiTokens.colorForCategory(item.category, idx)
                                val share =
                                    if (item.sharePercent > 0.0) {
                                        item.sharePercent
                                    } else if (useLotFallback && totalLots > 0) {
                                        (item.lotCount * 100.0) / totalLots
                                    } else {
                                        0.0
                                    }
                                CategoryRankingRow(
                                    name = item.category,
                                    meta =
                                        stringResource(
                                            R.string.report_category_consumed_meta,
                                            item.lotCount,
                                            formatSharePercent(share),
                                        ),
                                    valueText =
                                        if (item.totalValueVnd > 0L) {
                                            formatVnd(item.totalValueVnd)
                                        } else {
                                            stringResource(R.string.report_lots_count, item.lotCount)
                                        },
                                    shareFraction = (share / 100.0).toFloat().coerceIn(0f, 1f),
                                    accentColor = palette.stroke,
                                    containerColor = palette.container,
                                    isSelected = selectedCategoryName == item.category,
                                    onClick = { onSelectCategory(item.category) },
                                )
                            }
                        }
                    }
                }

                ReportCategoryMode.WASTED -> {
                    val items = report.wastedCategories
                    if (items.isEmpty()) {
                        Text(
                            text = stringResource(R.string.report_category_empty_wasted),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReportUiTokens.TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        val totalValue = items.sumOf { it.totalWastedValueVnd }
                        val totalLots = items.sumOf { it.totalLotCount }
                        val useLotFallback = totalValue <= 0L
                        val slices =
                            items.mapIndexed { idx, item ->
                                DonutSlice(
                                    category = item.category,
                                    weight =
                                        if (useLotFallback) {
                                            item.totalLotCount.toFloat()
                                        } else {
                                            item.totalWastedValueVnd.toFloat()
                                        },
                                    color = ReportUiTokens.colorForCategory(item.category, idx).stroke,
                                )
                            }
                        val centerPrimary =
                            if (useLotFallback) {
                                stringResource(R.string.report_lots_count, totalLots)
                            } else {
                                formatVndCompact(totalValue)
                            }
                        val subtitle = stringResource(R.string.report_category_donut_wasted_label)
                        val pillText = stringResource(R.string.report_category_donut_pill, totalLots, items.size)

                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CategoryDonutChart(
                                slices = slices,
                                selectedCategoryName = selectedCategoryName,
                                centerPrimaryText = centerPrimary,
                                centerSubtitle = subtitle,
                                centerPillText = pillText,
                                contentDescriptionText =
                                    stringResource(
                                        R.string.report_category_donut_cd,
                                        subtitle,
                                        centerPrimary,
                                        totalLots,
                                        items.size,
                                    ),
                                onSelectCategory = { tappedCategory -> onSelectCategory(tappedCategory) },
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items.forEachIndexed { idx, item ->
                                val palette = ReportUiTokens.colorForCategory(item.category, idx)
                                val share =
                                    if (item.sharePercent > 0.0) {
                                        item.sharePercent
                                    } else if (useLotFallback && totalLots > 0) {
                                        (item.totalLotCount * 100.0) / totalLots
                                    } else {
                                        0.0
                                    }
                                CategoryRankingRow(
                                    name = item.category,
                                    meta =
                                        stringResource(
                                            R.string.report_category_wasted_meta,
                                            item.discardedLotCount,
                                            item.expiredActiveLotCount,
                                        ),
                                    valueText =
                                        if (item.totalWastedValueVnd > 0L) {
                                            formatVnd(item.totalWastedValueVnd)
                                        } else {
                                            stringResource(R.string.report_lots_count, item.totalLotCount)
                                        },
                                    shareFraction = (share / 100.0).toFloat().coerceIn(0f, 1f),
                                    accentColor = palette.stroke,
                                    containerColor = palette.container,
                                    isSelected = selectedCategoryName == item.category,
                                    onClick = { onSelectCategory(item.category) },
                                )
                            }
                        }
                    }

                    // Recent waste items (up to 5) inside Wasted tab
                    val recent = report.recentWasteItems.take(5)
                    if (recent.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = ReportUiTokens.DividerHairline)
                        Text(
                            text = stringResource(R.string.report_recent_waste_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ReportUiTokens.TextPrimary,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent.forEach { item ->
                                RecentWasteItemRow(
                                    item = item,
                                    onOpenFood = onOpenFood,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRankingRow(
    name: String,
    meta: String,
    valueText: String,
    shareFraction: Float,
    accentColor: Color,
    containerColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    var played by remember { mutableStateOf(skipAnimation) }
    LaunchedEffect(Unit) { played = true }

    val targetFraction = if (played) shareFraction.coerceIn(0.03f, 1f) else 0.03f
    val animatedWidth by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (skipAnimation) tween(0) else tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "CategoryBarFill",
    )

    val rowShape = RoundedCornerShape(16.dp)

    Surface(
        shape = rowShape,
        color = if (isSelected) containerColor.copy(alpha = 0.55f) else Color.Transparent,
        border = if (isSelected) BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)) else null,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(rowShape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(10.dp).clip(CircleShape).background(accentColor),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ReportUiTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = ReportUiTokens.TextPrimary,
                    )
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = ReportUiTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(ReportUiTokens.ProgressTrack),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(animatedWidth)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentWasteItemRow(
    item: RecentWasteItem,
    onOpenFood: (String) -> Unit,
) {
    val isActionable = item.source == WasteSource.ACTIVE_EXPIRED && item.foodId.isNotBlank()
    val reasonLabel = decodeWasteReason(item.source, item.reasonCode)
    val openCd = stringResource(R.string.report_recent_waste_open_cd, item.name)
    val rowShape = RoundedCornerShape(16.dp)
    val rowModifier =
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(rowShape)
            .then(
                if (isActionable) {
                    Modifier
                        .clickable(role = Role.Button) { onOpenFood(item.foodId) }
                        .semantics { contentDescription = openCd }
                } else {
                    Modifier
                },
            )

    Surface(
        shape = rowShape,
        color = ReportUiTokens.SurfaceSubtle,
        border = BorderStroke(0.5.dp, ReportUiTokens.CardBorder),
        modifier = rowModifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ReportUiTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = ReportUiTokens.TextSecondary,
                    )
                    Surface(
                        shape = CircleShape,
                        color =
                            if (isActionable) {
                                ReportUiTokens.PillDangerBg
                            } else {
                                ReportUiTokens.PillWarningBg
                            },
                    ) {
                        Text(
                            text = reasonLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color =
                                if (isActionable) {
                                    ReportUiTokens.PillDangerText
                                } else {
                                    ReportUiTokens.PillWarningText
                                },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            if (item.valueVnd > 0L) {
                Text(
                    text = formatVnd(item.valueVnd),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = ReportUiTokens.PillDangerText,
                )
            }

            if (isActionable) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = ReportUiTokens.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EfficiencySummaryCard(report: FridgeReport) {
    val maxMetric = max(report.totalPurchasedVnd, max(report.totalConsumedVnd, report.totalWastedVnd)).coerceAtLeast(1L)
    val summarySentence =
        when {
            report.totalPurchasedVnd <= 0L && report.totalWastedVnd <= 0L -> {
                stringResource(R.string.report_summary_sentence_no_purchase)
            }

            report.lotSummary.expiringSoonLots > 0 -> {
                stringResource(
                    R.string.report_summary_sentence_expiring,
                    report.utilizationPercent,
                    report.lotSummary.expiringSoonLots,
                )
            }

            else -> {
                stringResource(
                    R.string.report_summary_sentence_clean,
                    report.utilizationPercent,
                )
            }
        }

    ReportSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = stringResource(R.string.report_summary_title),
                style = MaterialTheme.typography.titleMedium,
                color = ReportUiTokens.TextPrimary,
            )
            Text(
                text = summarySentence,
                style = MaterialTheme.typography.bodyMedium,
                color = ReportUiTokens.TextSecondary,
            )

            ComparisonProgressBar(
                label = stringResource(R.string.report_summary_bar_purchased),
                valueVnd = report.totalPurchasedVnd,
                fraction = (report.totalPurchasedVnd.toFloat() / maxMetric.toFloat()).coerceIn(0f, 1f),
                barColor = ReportUiTokens.ProgressPurchased,
            )
            ComparisonProgressBar(
                label = stringResource(R.string.report_summary_bar_consumed),
                valueVnd = report.totalConsumedVnd,
                fraction = (report.totalConsumedVnd.toFloat() / maxMetric.toFloat()).coerceIn(0f, 1f),
                barColor = ReportUiTokens.ProgressConsumed,
            )
            ComparisonProgressBar(
                label = stringResource(R.string.report_summary_bar_wasted),
                valueVnd = report.totalWastedVnd,
                fraction = (report.totalWastedVnd.toFloat() / maxMetric.toFloat()).coerceIn(0f, 1f),
                barColor = ReportUiTokens.ProgressWasted,
            )
        }
    }
}

@Composable
private fun ComparisonProgressBar(
    label: String,
    valueVnd: Long,
    fraction: Float,
    barColor: Color,
) {
    val context = LocalContext.current
    val skipAnimation = isReducedMotionEnabled(context) || LocalInspectionMode.current
    var played by remember { mutableStateOf(skipAnimation) }
    LaunchedEffect(Unit) { played = true }

    val targetFraction =
        if (played && valueVnd > 0L) {
            fraction.coerceIn(0.04f, 1f)
        } else {
            0f
        }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (skipAnimation) tween(0) else tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "SummaryBarFill",
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = ReportUiTokens.TextPrimary,
            )
            Text(
                text = formatVnd(valueVnd),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = ReportUiTokens.TextPrimary,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape)
                    .background(ReportUiTokens.ProgressTrack),
        ) {
            if (animatedFraction > 0f) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(animatedFraction)
                            .height(9.dp)
                            .clip(CircleShape)
                            .background(barColor),
                )
            }
        }
    }
}

@Composable
private fun PastelIconTile(
    icon: ImageVector,
    tint: Color,
    background: Color,
) {
    Box(
        modifier =
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun periodLabel(period: ReportPeriod): String =
    when (period) {
        ReportPeriod.WEEK -> stringResource(R.string.report_period_week)
        ReportPeriod.MONTH -> stringResource(R.string.report_period_month)
        ReportPeriod.QUARTER -> stringResource(R.string.report_period_quarter)
        ReportPeriod.ALL -> stringResource(R.string.report_period_all)
    }

@Preview(name = "Report · Full Data (Light)", showBackground = true, heightDp = 1600)
@Composable
private fun ReportScreenFullPreview() {
    FridgeWiseTheme {
        ReportScreen(
            state = ReportUiState.Content(report = sampleReport()),
            onRefresh = {},
            onRetry = {},
            onSelectPeriod = {},
            onSelectCategoryMode = {},
            onSelectBucket = {},
            onSelectCategory = {},
            onOpenFridgeManagement = {},
            onOpenFood = {},
            onSignInAgain = {},
        )
    }
}

@Preview(name = "Report · Empty Period (Light)", showBackground = true, heightDp = 700)
@Composable
private fun ReportScreenEmptyPreview() {
    FridgeWiseTheme {
        ReportScreen(
            state =
                ReportUiState.Content(
                    report =
                        FridgeReport(
                            fridge = Fridge("f1", "Tủ bếp nhà mình", FridgeRole.OWNER),
                            period = ReportPeriod.WEEK,
                            asOfDate = LocalDate.of(2026, 12, 12),
                            totalPurchasedVnd = 0L,
                            totalConsumedVnd = 0L,
                            totalDiscardedVnd = 0L,
                            activeExpiredValueVnd = 0L,
                            lotSummary = ReportLotSummary(0, 0, 0, 0),
                            categoryDistribution = emptyList(),
                            consumedCategories = emptyList(),
                            wastedCategories = emptyList(),
                            recentWasteItems = emptyList(),
                            bucketUnit = ReportBucketUnit.DAY,
                            timeSeries = emptyList(),
                            previousPeriod = null,
                        ),
                ),
            onRefresh = {},
            onRetry = {},
            onSelectPeriod = {},
            onSelectCategoryMode = {},
            onSelectBucket = {},
            onSelectCategory = {},
            onOpenFridgeManagement = {},
            onOpenFood = {},
            onSignInAgain = {},
        )
    }
}

private fun sampleReport(): FridgeReport =
    FridgeReport(
        fridge = Fridge("f1", "Tủ bếp nhà mình", FridgeRole.OWNER),
        period = ReportPeriod.MONTH,
        asOfDate = LocalDate.of(2026, 12, 12),
        totalPurchasedVnd = 1_450_000L,
        totalConsumedVnd = 1_020_000L,
        totalDiscardedVnd = 165_000L,
        activeExpiredValueVnd = 85_000L,
        lotSummary =
            ReportLotSummary(
                totalActiveLots = 18,
                expiringSoonLots = 3,
                expiredActiveLots = 2,
                noExpiryLots = 1,
            ),
        categoryDistribution =
            listOf(
                CategoryPurchaseItem("Thịt & Cá", 8, 4, 680_000L),
                CategoryPurchaseItem("Rau củ", 12, 6, 390_000L),
                CategoryPurchaseItem("Sữa & Trứng", 6, 5, 240_000L),
            ),
        consumedCategories =
            listOf(
                CategoryBreakdownItem("Thịt & Cá", 10, 6, 510_000L, 50.0),
                CategoryBreakdownItem("Rau củ", 14, 9, 310_000L, 30.4),
                CategoryBreakdownItem("Sữa & Trứng", 6, 4, 200_000L, 19.6),
            ),
        wastedCategories =
            listOf(
                WasteCategoryBreakdownItem("Rau củ", 3, 1, 95_000L, 45_000L, 140_000L, 56.0),
                WasteCategoryBreakdownItem("Sữa & Trứng", 1, 1, 70_000L, 40_000L, 110_000L, 44.0),
            ),
        recentWasteItems =
            listOf(
                RecentWasteItem(
                    foodId = "food-1",
                    name = "Sữa tươi không đường",
                    category = "Sữa & Trứng",
                    valueVnd = 40_000L,
                    source = WasteSource.ACTIVE_EXPIRED,
                    reasonCode = "EXPIRED",
                    occurredAt = Instant.parse("2026-12-10T00:00:00Z"),
                ),
                RecentWasteItem(
                    foodId = "food-2",
                    name = "Cải bó xôi",
                    category = "Rau củ",
                    valueVnd = 45_000L,
                    source = WasteSource.DISCARDED,
                    reasonCode = "SPOILED",
                    occurredAt = Instant.parse("2026-12-09T10:00:00Z"),
                ),
            ),
        bucketUnit = ReportBucketUnit.WEEK,
        timeSeries =
            listOf(
                ReportTimeBucket("2026-W47", "16/11", 320_000L, 260_000L, 30_000L),
                ReportTimeBucket("2026-W48", "23/11", 410_000L, 310_000L, 55_000L),
                ReportTimeBucket("2026-W49", "30/11", 380_000L, 240_000L, 40_000L),
                ReportTimeBucket("2026-W50", "07/12", 340_000L, 210_000L, 40_000L),
            ),
        previousPeriod = PreviousPeriodTotals(1_580_000L, 1_100_000L, 220_000L),
    )
