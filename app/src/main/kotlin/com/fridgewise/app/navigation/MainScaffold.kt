package com.fridgewise.app.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.inventory.InventoryUiTokens
import com.fridgewise.app.feature.profile.AccountAvatarUi
import com.fridgewise.app.feature.profile.ui.UserAvatar
import com.fridgewise.app.feature.recipe.RecipeUiTokens
import com.fridgewise.app.feature.recipe.favorites.LocalFavoriteSnackbar
import com.fridgewise.app.feature.recipe.pressScaleAnimation
import com.fridgewise.app.feature.report.ReportUiTokens
import com.fridgewise.app.ui.components.FridgeWiseBottomBar
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseWordmark
import com.fridgewise.app.ui.components.TopLevelDestination
import kotlinx.coroutines.launch

val LocalMainBottomBarPadding = staticCompositionLocalOf { 0.dp }

@Stable
data class RecipeTopBarState(
    val isSearchVisible: Boolean = false,
    val isCategoriesVisible: Boolean = false,
    val hasActiveSearchQuery: Boolean = false,
    val hasActiveCategory: Boolean = false,
    val onToggleSearch: () -> Unit = {},
    val onToggleCategories: () -> Unit = {},
)

private enum class TopBarSlotMode {
    RECIPES_HOME,
    INVENTORY,
    FAVORITES,
    MINIMAL,
}

/**
 * Main graph shell: an outer NavHost separates the 5-tab chrome ([MainTabsDestination]) from
 * full-screen overlays such as Fridge Management ([FridgeManagementDestination]), so per-tab
 * saved back stacks are never polluted and child scaffolds never stack double bars.
 *
 * @param recipesHome start screen of the Recipes tab.
 * @param recipesGraph extra destinations inside the Recipes tab (e.g. F20 categories); receives the
 *   tab NavController so they can navigate within the tab.
 * @param fridgesScreen optional full-screen Fridge Management screen (F06), opened from the top bar
 *   on the Inventory tab and receiving an `onBack` callback.
 * @param inventoryScreen optional Inventory tab screen (F05), receiving `onOpenFridgeManagement`.
 * @param recipeDetailScreen optional full-screen Recipe Detail overlay.
 * @param foodDetailScreen optional full-screen lot detail overlay (F23), opened from the Inventory tab.
 * @param accountGraph extra root-level destinations for the F04 account hub (Account, Edit Profile,
 *   Change Password); receives the root NavController.
 * @param recipeTopBarState optional state holder syncing TopBar Search/Categories toggles with [recipesHome].
 * @param errorMessage optional session-level error (e.g. sign-out failure) surfaced via Snackbar.
 * @param onErrorShown invoked after [errorMessage] has been displayed so callers can clear transient errors.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    accountEmail: String,
    accountAvatar: AccountAvatarUi? = null,
    recipesHome: @Composable (NavHostController) -> Unit,
    modifier: Modifier = Modifier,
    recipesGraph: NavGraphBuilder.(NavHostController) -> Unit = {},
    accountGraph: NavGraphBuilder.(NavHostController) -> Unit = {},
    fridgesScreen: (@Composable (onBack: () -> Unit) -> Unit)? = null,
    inventoryScreen: (@Composable (onOpenFridgeManagement: () -> Unit) -> Unit)? = null,
    reportScreen: (@Composable (onOpenFridgeManagement: () -> Unit, onOpenFood: (String) -> Unit) -> Unit)? = null,
    recipeDetailScreen: (@Composable (recipeId: String, onBack: () -> Unit) -> Unit)? = null,
    foodDetailScreen: (@Composable (foodId: String, onBack: () -> Unit) -> Unit)? = null,
    scanModeChooserSheet: (
        @Composable (
            onDismiss: () -> Unit,
            onSelectMode: (fridgeId: String, fridgeName: String, sourceType: ScanSourceType) -> Unit,
            onManageFridges: () -> Unit,
        ) -> Unit
    )? = null,
    scanFlowScreen: (
        @Composable (
            onClose: () -> Unit,
            onCompleted: (message: String) -> Unit,
        ) -> Unit
    )? = null,
    recipeTopBarState: RecipeTopBarState? = null,
    errorMessage: String? = null,
    onErrorShown: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
    rootNavController: NavHostController = rememberNavController(),
    favoritesScreen: (@Composable () -> Unit)? = null,
    startDestination: Any = MainTabsDestination,
) {
    val currentRecipesHome by rememberUpdatedState(recipesHome)
    val currentFridgesScreen by rememberUpdatedState(fridgesScreen)
    val currentInventoryScreen by rememberUpdatedState(inventoryScreen)
    val currentReportScreen by rememberUpdatedState(reportScreen)
    val currentRecipeDetailScreen by rememberUpdatedState(recipeDetailScreen)
    val currentScanModeChooserSheet by rememberUpdatedState(scanModeChooserSheet)
    val currentScanFlowScreen by rememberUpdatedState(scanFlowScreen)
    val currentFavoritesScreen by rememberUpdatedState(favoritesScreen)
    val currentFoodDetailScreen by rememberUpdatedState(foodDetailScreen)
    val currentAccountGraph by rememberUpdatedState(accountGraph)
    val currentOnErrorShown by rememberUpdatedState(onErrorShown)
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var fallbackSearchVisible by rememberSaveable { mutableStateOf(false) }
    var fallbackCategoriesVisible by rememberSaveable { mutableStateOf(false) }
    var isScanChooserVisible by rememberSaveable { mutableStateOf(false) }
    val activeRecipeTopBarState =
        recipeTopBarState
            ?: RecipeTopBarState(
                isSearchVisible = fallbackSearchVisible,
                isCategoriesVisible = fallbackCategoriesVisible,
                onToggleSearch = { fallbackSearchVisible = !fallbackSearchVisible },
                onToggleCategories = { fallbackCategoriesVisible = !fallbackCategoriesVisible },
            )
    val currentRecipeTopBarState by rememberUpdatedState(activeRecipeTopBarState)

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(errorMessage)
            currentOnErrorShown()
        }
    }

    NavHost(
        navController = rootNavController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        composable<MainTabsDestination> {
            val topBarState = currentRecipeTopBarState
            val backStackEntry by navController.currentBackStackEntryAsState()
            val selected =
                TopLevelDestination.entries.firstOrNull { tab ->
                    backStackEntry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
                } ?: if (backStackEntry == null) TopLevelDestination.RECIPES else null
            val isOnRecipesHome =
                backStackEntry == null ||
                    backStackEntry?.destination?.hasRoute(RecipesHomeDestination::class) == true
            val isRecipesHome = selected == TopLevelDestination.RECIPES && isOnRecipesHome
            val slotMode =
                when {
                    isRecipesHome -> TopBarSlotMode.RECIPES_HOME
                    selected == TopLevelDestination.INVENTORY -> TopBarSlotMode.INVENTORY
                    selected == TopLevelDestination.FAVORITES -> TopBarSlotMode.FAVORITES
                    else -> TopBarSlotMode.MINIMAL
                }
            ChompSystemBarsEffect(
                lightStatusBars = slotMode != TopBarSlotMode.INVENTORY,
                lightNavigationBars = true,
                enforceNavContrast = false,
            )
            val topAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

            LaunchedEffect(
                slotMode,
                topBarState.isSearchVisible,
                topBarState.isCategoriesVisible,
            ) {
                val currentOffset = topAppBarScrollBehavior.state.heightOffset
                if (currentOffset != 0f) {
                    AnimationState(initialValue = currentOffset).animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    ) {
                        topAppBarScrollBehavior.state.heightOffset = value
                    }
                }
            }

            val accountDescription = stringResource(R.string.cd_account_menu, accountEmail)
            val topBarContainerColor by animateColorAsState(
                targetValue =
                    when {
                        slotMode == TopBarSlotMode.RECIPES_HOME -> RecipeUiTokens.ListBgTop
                        slotMode == TopBarSlotMode.INVENTORY -> InventoryUiTokens.HeaderBgTop
                        slotMode == TopBarSlotMode.FAVORITES -> InventoryUiTokens.PageCanvas
                        selected == TopLevelDestination.REPORT -> ReportUiTokens.CanvasBg
                        else -> MaterialTheme.colorScheme.background
                    },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "MainTopBarBg",
            )

            val topBarDensity =
                LocalDensity.current.let { density ->
                    if (density.fontScale > 1.15f) {
                        Density(density = density.density, fontScale = 1.15f)
                    } else {
                        density
                    }
                }
            val scaffoldContainerColor by animateColorAsState(
                targetValue =
                    if (slotMode == TopBarSlotMode.FAVORITES) {
                        InventoryUiTokens.PageCanvas
                    } else {
                        MaterialTheme.colorScheme.background
                    },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "MainScaffoldBg",
            )
            val wordmarkStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp)

            Scaffold(
                modifier =
                    if (isRecipesHome) {
                        Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                    } else {
                        Modifier
                    },
                containerColor = scaffoldContainerColor,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (slotMode != TopBarSlotMode.FAVORITES) {
                        CompositionLocalProvider(LocalDensity provides topBarDensity) {
                            CenterAlignedTopAppBar(
                                expandedHeight =
                                    if (slotMode == TopBarSlotMode.INVENTORY) {
                                        44.dp
                                    } else {
                                        TopAppBarDefaults.TopAppBarExpandedHeight
                                    },
                                scrollBehavior = if (isRecipesHome) topAppBarScrollBehavior else null,
                                navigationIcon = {
                                    AnimatedContent(
                                        targetState = slotMode,
                                        transitionSpec = {
                                            (
                                                fadeIn(tween(180)) +
                                                    scaleIn(initialScale = 0.92f, animationSpec = tween(180))
                                            ) togetherWith (
                                                fadeOut(tween(140)) +
                                                    scaleOut(targetScale = 0.92f, animationSpec = tween(140))
                                            )
                                        },
                                        label = "TopBarNavSlot",
                                    ) { mode ->
                                        when (mode) {
                                            TopBarSlotMode.RECIPES_HOME -> {
                                                val active = topBarState.isSearchVisible
                                                RecipeTopBarActionButton(
                                                    isActive = active,
                                                    showActiveIndicator =
                                                        !active && topBarState.hasActiveSearchQuery,
                                                    inactiveIconRes = R.drawable.ic_recipe_search,
                                                    activeIconRes = R.drawable.ic_recipe_close,
                                                    contentDescription =
                                                        stringResource(
                                                            if (active) {
                                                                R.string.recipe_topbar_search_close
                                                            } else {
                                                                R.string.recipe_topbar_search_open
                                                            },
                                                        ),
                                                    testTag = "recipeTopSearchBtn",
                                                    onClick = topBarState.onToggleSearch,
                                                    modifier = Modifier.padding(start = 4.dp),
                                                )
                                            }

                                            TopBarSlotMode.INVENTORY,
                                            TopBarSlotMode.FAVORITES,
                                            TopBarSlotMode.MINIMAL,
                                            -> {
                                                Unit
                                            }
                                        }
                                    }
                                },
                                title = {
                                    FridgeWiseWordmark(
                                        style = wordmarkStyle,
                                        maxLines = 1,
                                        softWrap = false,
                                        autoSize =
                                            TextAutoSize.StepBased(
                                                minFontSize = 14.sp,
                                                maxFontSize = wordmarkStyle.fontSize,
                                            ),
                                        onGreenHeader = slotMode == TopBarSlotMode.INVENTORY,
                                    )
                                },
                                actions = {
                                    AnimatedContent(
                                        targetState = slotMode,
                                        transitionSpec = {
                                            (
                                                fadeIn(tween(180)) +
                                                    scaleIn(initialScale = 0.92f, animationSpec = tween(180))
                                            ) togetherWith (
                                                fadeOut(tween(140)) +
                                                    scaleOut(targetScale = 0.92f, animationSpec = tween(140))
                                            )
                                        },
                                        label = "TopBarActionsSlot",
                                    ) { mode ->
                                        when (mode) {
                                            TopBarSlotMode.RECIPES_HOME -> {
                                                val active = topBarState.isCategoriesVisible
                                                RecipeTopBarActionButton(
                                                    isActive = active,
                                                    showActiveIndicator =
                                                        !active && topBarState.hasActiveCategory,
                                                    inactiveIconRes = R.drawable.ic_recipe_categories_list,
                                                    activeIconRes = R.drawable.ic_recipe_close,
                                                    contentDescription =
                                                        stringResource(
                                                            if (active) {
                                                                R.string.recipe_topbar_categories_close
                                                            } else {
                                                                R.string.recipe_topbar_categories_open
                                                            },
                                                        ),
                                                    testTag = "recipeTopCategoriesBtn",
                                                    onClick = topBarState.onToggleCategories,
                                                    modifier = Modifier.padding(end = 4.dp),
                                                )
                                            }

                                            TopBarSlotMode.INVENTORY,
                                            TopBarSlotMode.FAVORITES,
                                            -> {
                                                Unit
                                            }

                                            TopBarSlotMode.MINIMAL -> {
                                                AccountTopBarAvatar(
                                                    avatar = accountAvatar,
                                                    fallbackEmail = accountEmail,
                                                    contentDescription = accountDescription,
                                                    onClick = {
                                                        rootNavController.navigate(AccountDestination) {
                                                            launchSingleTop = true
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                },
                                colors =
                                    TopAppBarDefaults.topAppBarColors(
                                        containerColor = topBarContainerColor,
                                        scrolledContainerColor = topBarContainerColor,
                                    ),
                            )
                        }
                    }
                },
                bottomBar = {
                    FridgeWiseBottomBar(
                        selected = selected,
                        onSelect = { tab ->
                            if (tab == TopLevelDestination.SCAN && currentScanModeChooserSheet != null) {
                                isScanChooserVisible = true
                            } else {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                    )
                },
            ) { innerPadding ->
                val layoutDirection = LocalLayoutDirection.current
                val navHostPadding =
                    PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = 0.dp,
                    )
                CompositionLocalProvider(
                    LocalMainBottomBarPadding provides innerPadding.calculateBottomPadding(),
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = RecipesGraph,
                        modifier = Modifier.padding(navHostPadding).consumeWindowInsets(navHostPadding),
                    ) {
                        navigation<RecipesGraph>(startDestination = RecipesHomeDestination) {
                            composable<RecipesHomeDestination> {
                                CompositionLocalProvider(LocalFavoriteSnackbar provides snackbarHostState) {
                                    currentRecipesHome(navController)
                                }
                            }
                            recipesGraph(navController)
                        }
                        composable<FavoritesDestination> {
                            CompositionLocalProvider(LocalFavoriteSnackbar provides snackbarHostState) {
                                currentFavoritesScreen?.invoke() ?: ComingSoon(TopLevelDestination.FAVORITES)
                            }
                        }
                        composable<ScanDestination> { ComingSoon(TopLevelDestination.SCAN) }
                        composable<InventoryDestination> {
                            currentInventoryScreen?.invoke {
                                rootNavController.navigate(FridgeManagementDestination) { launchSingleTop = true }
                            } ?: ComingSoon(TopLevelDestination.INVENTORY)
                        }
                        composable<ReportDestination> {
                            currentReportScreen?.invoke(
                                {
                                    rootNavController.navigate(FridgeManagementDestination) { launchSingleTop = true }
                                },
                                { foodId ->
                                    rootNavController.navigate(FoodDetailDestination(foodId)) { launchSingleTop = true }
                                },
                            ) ?: ComingSoon(TopLevelDestination.REPORT)
                        }
                    }
                }
            }

            if (isScanChooserVisible) {
                currentScanModeChooserSheet?.invoke(
                    { isScanChooserVisible = false },
                    { fridgeId, fridgeName, sourceType ->
                        isScanChooserVisible = false
                        rootNavController.navigate(
                            ScanFlowDestination(
                                fridgeId = fridgeId,
                                fridgeName = fridgeName,
                                sourceType = sourceType.name,
                            ),
                        ) {
                            launchSingleTop = true
                        }
                    },
                    {
                        isScanChooserVisible = false
                        rootNavController.navigate(FridgeManagementDestination) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }

        currentAccountGraph(rootNavController)

        composable<FridgeManagementDestination> {
            currentFridgesScreen?.invoke {
                rootNavController.popBackStack<FridgeManagementDestination>(inclusive = true)
            } ?: ComingSoon(TopLevelDestination.INVENTORY)
        }

        composable<ScanFlowDestination> {
            currentScanFlowScreen?.invoke(
                {
                    rootNavController.popBackStack<ScanFlowDestination>(inclusive = true)
                },
                { successMessage ->
                    rootNavController.popBackStack<ScanFlowDestination>(inclusive = true)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(successMessage)
                    }
                },
            ) ?: ComingSoon(TopLevelDestination.SCAN)
        }

        composable<RecipeDetailDestination> { entry ->
            val destination = entry.toRoute<RecipeDetailDestination>()
            currentRecipeDetailScreen?.invoke(destination.recipeId) {
                rootNavController.popBackStack<RecipeDetailDestination>(inclusive = true)
            } ?: ComingSoon(TopLevelDestination.RECIPES)
        }

        composable<FoodDetailDestination> { entry ->
            val destination = entry.toRoute<FoodDetailDestination>()
            currentFoodDetailScreen?.invoke(destination.foodId) {
                rootNavController.popBackStack<FoodDetailDestination>(inclusive = true)
            } ?: ComingSoon(TopLevelDestination.INVENTORY)
        }
    }
}

/**
 * 32dp circular avatar in the top bar (F04 D8) that opens the Account hub.
 * Shows the cached profile image, falling back to initials â€” from the profile
 * name when known, otherwise from the session email.
 */
@Composable
private fun AccountTopBarAvatar(
    avatar: AccountAvatarUi?,
    fallbackEmail: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .padding(end = 4.dp)
                .size(48.dp)
                .testTag("fwAccount")
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        UserAvatar(
            name = avatar?.name.orEmpty(),
            email = avatar?.email ?: fallbackEmail,
            avatarUrl = avatar?.avatarUrl,
            size = 32.dp,
        )
    }
}

@Composable
private fun RecipeTopBarActionButton(
    isActive: Boolean,
    showActiveIndicator: Boolean,
    @DrawableRes inactiveIconRes: Int,
    @DrawableRes activeIconRes: Int,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (isActive) RecipeUiTokens.InkPrimary else Color(0x99FFFFFF),
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "TopBarActionBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) RecipeUiTokens.InkPrimary else RecipeUiTokens.FilterPillBorder,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "TopBarActionBorder",
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActive) Color.White else RecipeUiTokens.InkPrimary,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "TopBarActionTint",
    )
    val iconRotation = remember { Animatable(0f) }
    var previousActive by remember { mutableStateOf(isActive) }
    LaunchedEffect(isActive) {
        if (previousActive != isActive) {
            previousActive = isActive
            if (!isInspection) {
                iconRotation.snapTo(if (isActive) -90f else 90f)
                iconRotation.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            } else {
                iconRotation.snapTo(0f)
            }
        }
    }

    val activeFilterState = stringResource(R.string.recipe_active_filter_state)
    Box(
        modifier =
            modifier
                .size(48.dp)
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.92f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, radius = 22.dp),
                    role = Role.Button,
                    onClick = onClick,
                ).testTag(testTag)
                .semantics {
                    this.contentDescription = contentDescription
                    if (showActiveIndicator) {
                        this.stateDescription = activeFilterState
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = isActive,
                    modifier = Modifier.graphicsLayer { rotationZ = iconRotation.value },
                    transitionSpec = {
                        (
                            fadeIn(tween(180)) +
                                scaleIn(
                                    initialScale = 0.75f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                )
                        ) togetherWith (
                            fadeOut(tween(120)) +
                                scaleOut(targetScale = 0.75f, animationSpec = tween(120))
                        )
                    },
                    label = "TopBarIconMorph",
                ) { active ->
                    Icon(
                        painter = painterResource(if (active) activeIconRes else inactiveIconRes),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showActiveIndicator,
            enter =
                scaleIn(
                    initialScale = 0.4f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                ) + fadeIn(tween(160)),
            exit = scaleOut(targetScale = 0.4f, animationSpec = tween(120)) + fadeOut(tween(100)),
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 3.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(10.dp)
                        .testTag("${testTag}_badge")
                        .clip(CircleShape)
                        .background(RecipeUiTokens.BrandEmerald)
                        .border(1.5.dp, RecipeUiTokens.ListBgTop, CircleShape),
            )
        }
    }
}

/** Honest placeholder for tabs whose feature PR has not landed yet (no fake data). */
@Composable
private fun ComingSoon(tab: TopLevelDestination) {
    val name = stringResource(tab.labelRes)
    FridgeWiseEmptyState(
        title = stringResource(R.string.state_coming_soon_title),
        message = stringResource(R.string.state_coming_soon_message, name),
    )
}
