package com.fridgewise.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fridgewise.app.R
import com.fridgewise.app.ui.theme.BrandGreen
import com.fridgewise.app.ui.theme.FridgeWiseTheme

/** The 5 top-level tabs from docs/UI_REFERENCE.md §3.2, in display order. */
enum class TopLevelDestination(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
    val isPrimaryAction: Boolean = false,
) {
    RECIPES(R.string.nav_recipes, R.drawable.ic_nav_recipes),
    FAVORITES(R.string.nav_favorites, R.drawable.ic_nav_favorite),
    SCAN(R.string.nav_scan, R.drawable.ic_nav_scan, isPrimaryAction = true),
    INVENTORY(R.string.nav_inventory, R.drawable.ic_nav_inventory),
    REPORT(R.string.nav_report, R.drawable.ic_nav_report),
    ;

    val testTag: String get() = "fwNav_${name.lowercase()}"
}

/** Color tokens for [FridgeWiseBottomBar]. */
@Immutable
data class FridgeWiseBottomBarColors(
    val containerColor: Color,
    val activeIndicatorColor: Color,
    val activeContentColor: Color,
    val inactiveContentColor: Color,
    val primaryActionContainerColor: Color,
    val primaryActionContentColor: Color,
    val shadowColor: Color,
)

/** Default color mapping for [FridgeWiseBottomBar] backed by [MaterialTheme.colorScheme]. */
object FridgeWiseBottomBarDefaults {
    @Composable
    fun colors(
        containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
        activeIndicatorColor: Color = MaterialTheme.colorScheme.secondaryContainer,
        activeContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
        inactiveContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        primaryActionContainerColor: Color = BrandGreen,
        primaryActionContentColor: Color = Color.White,
        shadowColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
    ): FridgeWiseBottomBarColors =
        FridgeWiseBottomBarColors(
            containerColor = containerColor,
            activeIndicatorColor = activeIndicatorColor,
            activeContentColor = activeContentColor,
            inactiveContentColor = inactiveContentColor,
            primaryActionContainerColor = primaryActionContainerColor,
            primaryActionContentColor = primaryActionContentColor,
            shadowColor = shadowColor,
        )
}

private val BottomBarOuterPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)
private val BottomBarInnerPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
private val BottomBarHeight = 54.dp
private val BottomBarMaxWidth = 560.dp
private val BottomBarShadowElevation = 10.dp
private val PrimaryActionSlotWidth = 56.dp
private val PrimaryActionSize = 44.dp
private val RegularTabIconSize = 24.dp
private const val TAB_CONTENT_ANIM_DURATION_MS = 180

/**
 * Floating pill-shaped bottom navigation bar with a sliding active tab capsule and a centered
 * circular primary action button.
 */
@Composable
fun FridgeWiseBottomBar(
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    colors: FridgeWiseBottomBarColors = FridgeWiseBottomBarDefaults.colors(),
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Color.Transparent)
                .navigationBarsPadding()
                .padding(BottomBarOuterPadding),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = BottomBarMaxWidth)
                    .fillMaxWidth()
                    .height(BottomBarHeight)
                    .shadow(
                        elevation = BottomBarShadowElevation,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = colors.shadowColor,
                        spotColor = colors.shadowColor,
                    ),
            shape = CircleShape,
            color = colors.containerColor,
            shadowElevation = 0.dp,
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().padding(BottomBarInnerPadding),
            ) {
                val density = LocalDensity.current
                val layoutDirection = LocalLayoutDirection.current
                val isInspection = LocalInspectionMode.current

                val destinations = TopLevelDestination.entries
                val regularCount = destinations.count { !it.isPrimaryAction }.coerceAtLeast(1)
                val primaryCount = destinations.count { it.isPrimaryAction }
                val regularTabWidth =
                    ((maxWidth - PrimaryActionSlotWidth * primaryCount) / regularCount).coerceAtLeast(0.dp)

                val isRegularSelected = selected != null && !selected.isPrimaryAction
                val lastRegularHolder = remember { ActiveRegularTabHolder(selected?.takeIf { !it.isPrimaryAction }) }

                val indicatorAlpha by animateFloatAsState(
                    targetValue = if (isRegularSelected) 1f else 0f,
                    animationSpec = tween(durationMillis = TAB_CONTENT_ANIM_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "BottomBarIndicatorAlpha",
                )
                val indicatorScale by animateFloatAsState(
                    targetValue = if (isRegularSelected) 1f else 0.92f,
                    animationSpec = tween(durationMillis = TAB_CONTENT_ANIM_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "BottomBarIndicatorScale",
                )

                val activeRegularTab =
                    if (isRegularSelected) {
                        lastRegularHolder.value = selected
                        selected
                    } else if (!isInspection && indicatorAlpha > 0f) {
                        lastRegularHolder.value
                    } else {
                        lastRegularHolder.value = null
                        null
                    }

                if (activeRegularTab != null && regularTabWidth > 0.dp) {
                    val targetOffsetDp =
                        calculateRegularTabOffset(
                            destination = activeRegularTab,
                            destinations = destinations,
                            regularTabWidth = regularTabWidth,
                            primarySlotWidth = PrimaryActionSlotWidth,
                        )
                    val animatedOffsetDp by animateDpAsState(
                        targetValue = targetOffsetDp,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f),
                        label = "BottomBarIndicatorOffset",
                    )
                    val resolvedOffsetDp = if (isInspection) targetOffsetDp else animatedOffsetDp
                    val resolvedAlpha = if (isInspection) (if (isRegularSelected) 1f else 0f) else indicatorAlpha
                    val resolvedScale = if (isInspection) (if (isRegularSelected) 1f else 0.92f) else indicatorScale

                    if (resolvedAlpha > 0f) {
                        Box(
                            modifier =
                                Modifier
                                    .width(regularTabWidth)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val offsetPx = with(density) { resolvedOffsetDp.toPx() }
                                        translationX =
                                            if (layoutDirection == LayoutDirection.Rtl) -offsetPx else offsetPx
                                        alpha = resolvedAlpha
                                        scaleX = resolvedScale
                                        scaleY = resolvedScale
                                    }.background(color = colors.activeIndicatorColor, shape = CircleShape),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    destinations.forEach { destination ->
                        if (destination.isPrimaryAction) {
                            PrimaryActionSlot(
                                destination = destination,
                                colors = colors,
                                onClick = { onSelect(destination) },
                            )
                        } else {
                            RegularTabSlot(
                                destination = destination,
                                isSelected = destination == selected,
                                colors = colors,
                                onClick = { onSelect(destination) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }
    }
}

private class ActiveRegularTabHolder(
    var value: TopLevelDestination? = null,
)

private fun calculateRegularTabOffset(
    destination: TopLevelDestination,
    destinations: List<TopLevelDestination>,
    regularTabWidth: Dp,
    primarySlotWidth: Dp,
): Dp {
    var x = 0.dp
    for (entry in destinations) {
        if (entry == destination) return x
        x += if (entry.isPrimaryAction) primarySlotWidth else regularTabWidth
    }
    return 0.dp
}

@Composable
private fun RegularTabSlot(
    destination: TopLevelDestination,
    isSelected: Boolean,
    colors: FridgeWiseBottomBarColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val label = stringResource(destination.labelRes)

    val targetContentColor = if (isSelected) colors.activeContentColor else colors.inactiveContentColor
    val animatedContentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(durationMillis = TAB_CONTENT_ANIM_DURATION_MS, easing = FastOutSlowInEasing),
        label = "NavTabContentColor",
    )
    val contentColor = if (isInspection) targetContentColor else animatedContentColor

    val targetScale = if (isSelected) 1.06f else 1f
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = TAB_CONTENT_ANIM_DURATION_MS, easing = FastOutSlowInEasing),
        label = "NavTabIconScale",
    )
    val iconScale = if (isInspection) targetScale else animatedScale

    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .testTag(destination.testTag)
                .semantics { contentDescription = label }
                .selectable(
                    selected = isSelected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                ).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(destination.iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier =
                Modifier
                    .size(RegularTabIconSize)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
        )
    }
}

@Composable
private fun PrimaryActionSlot(
    destination: TopLevelDestination,
    colors: FridgeWiseBottomBarColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val label = stringResource(destination.labelRes)

    Box(
        modifier = modifier.width(PrimaryActionSlotWidth).fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(PrimaryActionSize)
                    .bottomBarPressScale(interactionSource = interactionSource, pressedScale = 0.92f)
                    .background(color = colors.primaryActionContainerColor, shape = CircleShape)
                    .clip(CircleShape)
                    .testTag(destination.testTag)
                    .semantics { contentDescription = label }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(destination.iconRes),
                contentDescription = null,
                tint = colors.primaryActionContentColor,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Spring bounce press scale animation evaluated in the Draw phase via [graphicsLayer]
 * so the primary center action responds at 60/120fps without relayouts.
 */
@Composable
private fun Modifier.bottomBarPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.92f,
): Modifier {
    val isInspection = LocalInspectionMode.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !isInspection) pressedScale else 1f,
        animationSpec =
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        label = "BottomBarPrimaryPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Preview(name = "BottomBar · Light", showBackground = true)
@Composable
private fun FridgeWiseBottomBarPreview() {
    FridgeWiseTheme {
        Box(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
            FridgeWiseBottomBar(selected = TopLevelDestination.INVENTORY, onSelect = {})
        }
    }
}

@Preview(name = "BottomBar · Interactive", showBackground = true)
@Composable
private fun FridgeWiseBottomBarInteractivePreview() {
    FridgeWiseTheme {
        var selected by remember { mutableStateOf<TopLevelDestination?>(TopLevelDestination.RECIPES) }
        Box(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
            FridgeWiseBottomBar(
                selected = selected,
                onSelect = { destination ->
                    if (!destination.isPrimaryAction) {
                        selected = destination
                    }
                },
            )
        }
    }
}
