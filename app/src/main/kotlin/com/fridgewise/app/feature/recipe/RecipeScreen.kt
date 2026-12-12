package com.fridgewise.app.feature.recipe

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethod
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import com.fridgewise.app.feature.recipe.favorites.FavoriteCardButton
import com.fridgewise.app.navigation.LocalMainBottomBarPadding
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun RecipeRoute(
    sessionId: String,
    isSearchVisible: Boolean = false,
    isCategoriesVisible: Boolean = false,
    onDismissSearch: () -> Unit = {},
    onToggleCategories: () -> Unit = {},
    onActiveFilterStateChanged: (hasQuery: Boolean, hasCategory: Boolean) -> Unit = { _, _ -> },
    onOpenRecipe: (String) -> Unit = {},
    onSignInAgain: () -> Unit = {},
    viewModel: RecipeViewModel = hiltViewModel(),
) {
    LaunchedEffect(sessionId) { viewModel.onSessionChanged(sessionId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val selectedMethod by viewModel.selectedMethod.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val isCategoriesLoading by viewModel.isCategoriesLoading.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()

    val hasQuery = query.isNotBlank()
    val hasCategory = selectedCategory != null
    LaunchedEffect(hasQuery, hasCategory) {
        onActiveFilterStateChanged(hasQuery, hasCategory)
    }

    RecipeScreen(
        state = state,
        query = query,
        selectedMethod = selectedMethod,
        onQueryChange = viewModel::onQueryChange,
        onMethodSelected = viewModel::onMethodSelected,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
        onRetryLoadMore = viewModel::retryLoadMore,
        onSearch = viewModel::submitSearch,
        categories = categories,
        isCategoriesLoading = isCategoriesLoading,
        selectedCategory = selectedCategory,
        totalCount = totalCount,
        onCategorySelected = viewModel::onCategorySelected,
        onClearFilters = viewModel::clearFilters,
        onRecipeClick = onOpenRecipe,
        onSignInAgain = onSignInAgain,
        isSearchVisible = isSearchVisible,
        isCategoriesVisible = isCategoriesVisible,
        onDismissSearch = onDismissSearch,
        onToggleCategories = onToggleCategories,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeScreen(
    state: RecipeUiState,
    query: String,
    selectedMethod: String,
    onQueryChange: (String) -> Unit,
    onMethodSelected: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRetryLoadMore: () -> Unit = onRetry,
    onSearch: () -> Unit = {},
    categories: List<RecipeCategory> = emptyList(),
    isCategoriesLoading: Boolean = false,
    selectedCategory: String? = null,
    totalCount: Int = defaultTotalCount(state),
    onCategorySelected: (String?) -> Unit = {},
    onClearFilters: () -> Unit = {},
    onRecipeClick: (String) -> Unit = {},
    isSearchVisible: Boolean = false,
    isCategoriesVisible: Boolean = false,
    onDismissSearch: () -> Unit = {},
    onToggleCategories: () -> Unit = {},
    onScrollCollapsePanels: () -> Unit = {},
    onSignInAgain: () -> Unit = {},
) {
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val currentIsSearchVisible by rememberUpdatedState(isSearchVisible)
    val currentOnScrollCollapsePanels by rememberUpdatedState(onScrollCollapsePanels)
    var previousSearchVisible by rememberSaveable { mutableStateOf(isSearchVisible) }
    var previousCategoriesVisible by rememberSaveable { mutableStateOf(isCategoriesVisible) }
    var pendingSearchFocus by remember { mutableStateOf(false) }

    LaunchedEffect(isSearchVisible) {
        val wasVisible = previousSearchVisible
        previousSearchVisible = isSearchVisible
        if (!wasVisible && isSearchVisible) {
            pendingSearchFocus = true
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0)
            }
        } else if (wasVisible && !isSearchVisible) {
            pendingSearchFocus = false
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    LaunchedEffect(isCategoriesVisible) {
        val wasVisible = previousCategoriesVisible
        previousCategoriesVisible = isCategoriesVisible
        if (!wasVisible && isCategoriesVisible) {
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { currentIsSearchVisible && listState.firstVisibleItemIndex >= 2 }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                keyboardController?.hide()
                focusManager.clearFocus()
                currentOnScrollCollapsePanels()
            }
    }

    val recipes =
        when (state) {
            is RecipeUiState.Content -> state.recipes
            is RecipeUiState.LoadingMore -> state.recipes
            is RecipeUiState.PaginationError -> state.recipes
            else -> emptyList()
        }
    val canLoadMore = (state as? RecipeUiState.Content)?.hasMore == true
    val isLoadingMore = state is RecipeUiState.LoadingMore
    val paginationError = (state as? RecipeUiState.PaginationError)?.message

    LaunchedEffect(listState, recipes.size, canLoadMore) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            canLoadMore && recipes.isNotEmpty() && lastVisible >= info.totalItemsCount - 3
        }.distinctUntilChanged().filter { it }.collect { onLoadMore() }
    }

    val gridRows = remember(recipes, isGridView) { if (isGridView) recipes.chunked(2) else emptyList() }
    val bottomBarPadding = LocalMainBottomBarPadding.current

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val gradient =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    RecipeUiTokens.ListBgTop,
                                    RecipeUiTokens.ListBgMid,
                                    RecipeUiTokens.ListBgBottom,
                                ),
                        )
                    onDrawBehind { drawRect(brush = gradient) }
                }.imePadding(),
    ) {
        LazyColumn(
            state = listState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag(if (isGridView) "recipeGridList" else "recipeShowcaseList"),
            contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp + bottomBarPadding),
            verticalArrangement = Arrangement.Top,
        ) {
            item(key = "header_categories", contentType = "header-categories") {
                AnimatedVisibility(
                    visible = isCategoriesVisible,
                    enter =
                        expandVertically(
                            animationSpec =
                                spring(
                                    dampingRatio = 0.82f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                        ) + fadeIn(tween(220)),
                    exit =
                        shrinkVertically(
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        ) + fadeOut(tween(150)),
                ) {
                    RecipeCategoryBar(
                        categories = categories,
                        isLoading = isCategoriesLoading,
                        selectedCategory = selectedCategory,
                        onCategorySelected = onCategorySelected,
                    )
                }
            }

            item(key = "header_search", contentType = "header-search") {
                AnimatedVisibility(
                    visible = isSearchVisible,
                    enter =
                        expandVertically(
                            animationSpec =
                                spring(
                                    dampingRatio = 0.84f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                        ) + fadeIn(tween(200)) + slideInVertically(tween(220)) { -it / 4 },
                    exit =
                        shrinkVertically(
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        ) + fadeOut(tween(150)),
                ) {
                    RecipeSearchBar(
                        query = query,
                        focusRequester = searchFocusRequester,
                        pendingFocus = pendingSearchFocus,
                        onFocusHandled = { pendingSearchFocus = false },
                        onQueryChange = onQueryChange,
                        onSearch = onSearch,
                        onDismissSearch = onDismissSearch,
                    )
                }
            }

            item(key = "header_toolbar", contentType = "header-toolbar") {
                RecipeToolbarRow(
                    isCountLoading = state is RecipeUiState.Initial || state is RecipeUiState.Loading,
                    totalCount = totalCount,
                    selectedCategory = selectedCategory,
                    selectedMethod = selectedMethod,
                    isGridView = isGridView,
                    onToggleViewMode = { isGridView = !isGridView },
                    onOpenFilterSheet = { showFilterSheet = true },
                )
            }

            item(key = "header_active_chips", contentType = "header-active-chips") {
                val showCategoryChip = selectedCategory != null && !isCategoriesVisible
                val showQueryChip = query.isNotBlank() && !isSearchVisible
                val showMethodChip = selectedMethod != RecipeCookingMethods.ALL
                val hasAnyChip = showCategoryChip || showQueryChip || showMethodChip

                val chipExitCache = remember { ActiveChipExitCache() }
                SideEffect {
                    if (hasAnyChip) {
                        chipExitCache.category = selectedCategory.takeIf { showCategoryChip }
                        chipExitCache.query = query.takeIf { showQueryChip }
                        chipExitCache.method = selectedMethod.takeIf { showMethodChip }
                    }
                }

                AnimatedVisibility(
                    visible = hasAnyChip,
                    enter =
                        expandVertically(
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        ) + fadeIn(tween(160)),
                    exit =
                        shrinkVertically(
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                        ) + fadeOut(tween(120)),
                ) {
                    ActiveFiltersChipRow(
                        selectedCategory =
                            if (hasAnyChip) {
                                selectedCategory.takeIf { showCategoryChip }
                            } else {
                                chipExitCache.category
                            },
                        query =
                            if (hasAnyChip) {
                                query.takeIf { showQueryChip }
                            } else {
                                chipExitCache.query
                            },
                        selectedMethod =
                            if (hasAnyChip) {
                                selectedMethod.takeIf { showMethodChip }
                            } else {
                                chipExitCache.method
                            },
                        enabled = hasAnyChip,
                        onClearCategory = { onCategorySelected(null) },
                        onClearQuery = { onQueryChange("") },
                        onClearMethod = { onMethodSelected(RecipeCookingMethods.ALL) },
                    )
                }
            }

            when (state) {
                RecipeUiState.Initial,
                RecipeUiState.Loading,
                -> {
                    items(
                        count = 3,
                        key = { index -> "skeleton_$index" },
                        contentType = { "recipe-skeleton" },
                    ) { index ->
                        RecipeSkeletonCard(
                            index = index,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        )
                    }
                }

                is RecipeUiState.Empty -> {
                    item(key = "state_empty", contentType = "state-empty") {
                        EmptyState(
                            query = state.query,
                            hasActiveFilters =
                                selectedCategory != null ||
                                    selectedMethod != RecipeCookingMethods.ALL ||
                                    query.isNotBlank(),
                            onClearFilters = onClearFilters,
                        )
                    }
                }

                is RecipeUiState.Error -> {
                    item(key = "state_error", contentType = "state-error") {
                        ErrorState(
                            message = state.message,
                            onAction = if (state.requiresSignIn) onSignInAgain else onRetry,
                            actionLabel =
                                if (state.requiresSignIn) R.string.recipe_sign_in_again else R.string.recipe_retry,
                        )
                    }
                }

                is RecipeUiState.Content,
                is RecipeUiState.LoadingMore,
                is RecipeUiState.PaginationError,
                -> {
                    if (!isGridView) {
                        items(
                            items = recipes,
                            key = { it.id },
                            contentType = { "recipe-showcase" },
                        ) { recipe ->
                            RecipeShowcaseCard(
                                recipe = recipe,
                                onClick = { onRecipeClick(recipe.id) },
                                modifier =
                                    Modifier
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                                        .animateItem(),
                            )
                        }
                    } else {
                        items(
                            items = gridRows,
                            key = { row -> row.joinToString(separator = "|") { it.id } },
                            contentType = { row -> "recipe-grid-${row.size}" },
                        ) { row ->
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                                        .height(IntrinsicSize.Max)
                                        .animateItem(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                row.forEach { recipe ->
                                    RecipeCompactGridCard(
                                        recipe = recipe,
                                        onClick = { onRecipeClick(recipe.id) },
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                                if (row.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (isLoadingMore) {
                        item(key = "loading-more", contentType = "pagination-status") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = RecipeUiTokens.InkPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.recipe_loading_more),
                                    fontFamily = BodyFontFamily,
                                    fontSize = 13.sp,
                                    color = RecipeUiTokens.InkSecondary,
                                )
                            }
                        }
                    }

                    paginationError?.let { message ->
                        item(key = "pagination-error", contentType = "pagination-status") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = message.asString(),
                                    textAlign = TextAlign.Center,
                                    fontFamily = BodyFontFamily,
                                    fontSize = 14.sp,
                                    color = RecipeUiTokens.InkPrimary,
                                )
                                Spacer(Modifier.height(8.dp))
                                val retryInteraction = remember { MutableInteractionSource() }
                                Button(
                                    onClick = onRetryLoadMore,
                                    interactionSource = retryInteraction,
                                    shape = CircleShape,
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = RecipeUiTokens.InkPrimary,
                                            contentColor = Color.White,
                                        ),
                                    modifier =
                                        Modifier.pressScaleAnimation(
                                            interactionSource = retryInteraction,
                                            pressedScale = 0.95f,
                                        ),
                                ) {
                                    Text(
                                        text = stringResource(R.string.recipe_retry_more),
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Soft 10dp top fade so cards never clip harshly against the top edge when scrolled.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .align(Alignment.TopCenter)
                    .drawWithCache {
                        val fade =
                            Brush.verticalGradient(
                                colors = listOf(RecipeUiTokens.ListBgTop, Color.Transparent),
                            )
                        onDrawBehind { drawRect(brush = fade) }
                    },
        )
    }

    if (showFilterSheet) {
        MethodFilterBottomSheet(
            selectedMethod = selectedMethod,
            onMethodSelected = { method ->
                onMethodSelected(method)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }
}

@Composable
private fun RecipeCategoryBar(
    categories: List<RecipeCategory>,
    isLoading: Boolean,
    selectedCategory: String?,
    onCategorySelected: (String?) -> Unit,
) {
    val isInspection = LocalInspectionMode.current
    LazyRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp)
                .testTag("recipeCategoryBar"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "cat_all", contentType = "category-tab") {
            RecipeCategoryTabItem(
                label = stringResource(R.string.recipe_category_all),
                iconRes = RecipeCategoryIcons.iconForCategoryTab(null),
                selected = selectedCategory == null,
                isInspection = isInspection,
                testTag = "recipeCategory_all",
                onClick = { onCategorySelected(null) },
            )
        }

        if (categories.isEmpty() && isLoading) {
            items(
                count = 5,
                key = { index -> "cat_skel_$index" },
                contentType = { "category-skeleton" },
            ) {
                CategoryTabSkeleton()
            }
        } else {
            items(
                items = categories,
                key = { it.name },
                contentType = { "category-tab" },
            ) { category ->
                RecipeCategoryTabItem(
                    label = category.name,
                    iconRes = RecipeCategoryIcons.iconForCategoryTab(category.name),
                    selected = selectedCategory == category.name,
                    isInspection = isInspection,
                    testTag = "recipeCategory_${category.name}",
                    onClick = { onCategorySelected(category.name) },
                )
            }
        }
    }
}

@Composable
private fun RecipeCategoryTabItem(
    label: String,
    iconRes: Int,
    selected: Boolean,
    isInspection: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.10f else 1.0f,
        animationSpec =
            if (isInspection) {
                tween(0)
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
            },
        label = "CategoryIconScale",
    )
    val ringAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = if (isInspection) 0 else 180),
        label = "CategoryRingAlpha",
    )
    val sparkleRotation by animateFloatAsState(
        targetValue = if (selected) 0f else -16f,
        animationSpec =
            if (isInspection) {
                tween(0)
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                )
            },
        label = "SparkleTwist",
    )

    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier =
            Modifier
                .widthIn(min = 76.dp)
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.94f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                ).semantics { this.selected = selected }
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)
                .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(66.dp)
                        .graphicsLayer {
                            alpha = ringAlpha
                            val ringScale = if (selected) 1f else 0.9f
                            scaleX = ringScale
                            scaleY = ringScale
                        }.border(
                            width = 2.5.dp,
                            color = RecipeUiTokens.CategoryRingActive,
                            shape = CircleShape,
                        ),
            )

            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .size(52.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter =
                    scaleIn(
                        initialScale = 0.45f,
                        animationSpec =
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                    ) + fadeIn(tween(150)),
                exit = scaleOut(targetScale = 0.6f, animationSpec = tween(120)) + fadeOut(tween(100)),
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-3).dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_recipe_sparkle),
                    contentDescription = null,
                    tint = RecipeUiTokens.CategoryRingActive,
                    modifier =
                        Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = sparkleRotation },
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            fontFamily = if (selected) DisplayFontFamily else BodyFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = if (selected) 13.sp else 12.sp,
            lineHeight = 16.sp,
            letterSpacing = if (selected) (-0.1).sp else 0.sp,
            color = if (selected) RecipeUiTokens.CategoryLabelActive else RecipeUiTokens.CategoryLabelInactive,
        )
    }
}

@Composable
private fun CategoryTabSkeleton() {
    Column(
        modifier = Modifier.width(76.dp).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(RecipeUiTokens.SkeletonLight),
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier =
                Modifier
                    .width(48.dp)
                    .height(11.dp)
                    .clip(CircleShape)
                    .background(RecipeUiTokens.SkeletonLight),
        )
    }
}

@Composable
private fun RecipeSearchBar(
    query: String,
    focusRequester: FocusRequester,
    pendingFocus: Boolean,
    onFocusHandled: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onDismissSearch: () -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(pendingFocus) {
        if (pendingFocus) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
            onFocusHandled()
        }
    }

    Surface(
        shape = CircleShape,
        color = RecipeUiTokens.SearchSurface,
        border = BorderStroke(1.dp, RecipeUiTokens.SearchBorder),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
                .heightIn(min = 48.dp)
                .testTag("recipeSearchField"),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = if (query.isEmpty()) 14.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_recipe_search),
                contentDescription = null,
                tint = RecipeUiTokens.InkSecondary,
                modifier = Modifier.size(18.dp),
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle =
                        TextStyle(
                            fontFamily = BodyFontFamily,
                            fontSize = 14.sp,
                            color = RecipeUiTokens.InkPrimary,
                        ),
                    cursorBrush = SolidColor(RecipeUiTokens.DeepPine),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions =
                        KeyboardActions(
                            onSearch = {
                                onSearch()
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            },
                        ),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.recipe_search_placeholder),
                                    fontFamily = BodyFontFamily,
                                    fontSize = 14.sp,
                                    color = RecipeUiTokens.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("recipeSearchInput"),
                )
            }

            if (query.isNotEmpty()) {
                val clearDesc = stringResource(R.string.recipe_search_clear)
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = clearDesc },
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = RecipeUiTokens.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeToolbarRow(
    isCountLoading: Boolean,
    totalCount: Int,
    selectedCategory: String?,
    selectedMethod: String,
    isGridView: Boolean,
    onToggleViewMode: () -> Unit,
    onOpenFilterSheet: () -> Unit,
) {
    val countHeadline =
        if (selectedCategory == null) {
            stringResource(R.string.recipe_count_all, totalCount)
        } else {
            stringResource(R.string.recipe_count_category, totalCount, selectedCategory)
        }
    val hasActiveFilter = selectedMethod != RecipeCookingMethods.ALL
    val filterButtonDesc = stringResource(R.string.recipe_filter_button_cd)
    val toggleDesc =
        stringResource(
            if (isGridView) R.string.recipe_view_list_cd else R.string.recipe_view_grid_cd,
        )

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (isCountLoading) {
                Box(
                    modifier =
                        Modifier
                            .width(136.dp)
                            .height(22.dp)
                            .clip(CircleShape)
                            .background(RecipeUiTokens.SkeletonLight),
                )
            } else {
                AnimatedContent(
                    targetState = countHeadline,
                    transitionSpec = {
                        (
                            slideInVertically(tween(200)) { it / 3 } +
                                fadeIn(tween(180))
                        ) togetherWith (
                            slideOutVertically(tween(150)) { -it / 3 } +
                                fadeOut(tween(140))
                        )
                    },
                    label = "RecipeCountTransition",
                ) { headline ->
                    Text(
                        text = headline,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        letterSpacing = (-0.3).sp,
                        color = RecipeUiTokens.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isInspection = LocalInspectionMode.current
            val viewModeRotation = remember { Animatable(0f) }
            var previousIsGrid by remember { mutableStateOf(isGridView) }
            LaunchedEffect(isGridView) {
                if (previousIsGrid != isGridView) {
                    previousIsGrid = isGridView
                    if (!isInspection) {
                        viewModeRotation.snapTo(if (isGridView) -90f else 90f)
                        viewModeRotation.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        )
                    } else {
                        viewModeRotation.snapTo(0f)
                    }
                }
            }
            val toggleInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onToggleViewMode,
                interactionSource = toggleInteraction,
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .pressScaleAnimation(interactionSource = toggleInteraction, pressedScale = 0.92f)
                        .testTag("recipeViewModeToggle")
                        .semantics { contentDescription = toggleDesc },
            ) {
                AnimatedContent(
                    targetState = isGridView,
                    modifier = Modifier.graphicsLayer { rotationZ = viewModeRotation.value },
                    transitionSpec = {
                        (
                            fadeIn(tween(180)) +
                                scaleIn(
                                    initialScale = 0.78f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                )
                        ) togetherWith (
                            fadeOut(tween(120)) +
                                scaleOut(targetScale = 0.78f, animationSpec = tween(120))
                        )
                    },
                    label = "ViewModeIconMorph",
                ) { grid ->
                    Icon(
                        painter =
                            painterResource(
                                if (grid) R.drawable.ic_recipe_list_view else R.drawable.ic_recipe_grid_view,
                            ),
                        contentDescription = null,
                        tint = RecipeUiTokens.InkPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            val filterInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = onOpenFilterSheet,
                interactionSource = filterInteraction,
                shape = CircleShape,
                color = RecipeUiTokens.FilterPillSurface,
                border = BorderStroke(1.dp, RecipeUiTokens.FilterPillBorder),
                modifier =
                    Modifier
                        .heightIn(min = 38.dp)
                        .pressScaleAnimation(interactionSource = filterInteraction, pressedScale = 0.92f)
                        .testTag("recipeMethodFilterBtn")
                        .semantics { contentDescription = filterButtonDesc },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_recipe_filter),
                        contentDescription = null,
                        tint = RecipeUiTokens.InkPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    if (hasActiveFilter) {
                        Box(
                            modifier =
                                Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(RecipeUiTokens.FilterActiveBadgeBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "1",
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = RecipeUiTokens.FilterActiveBadgeFg,
                            )
                        }
                    }
                }
            }
        }
    }
}

private class ActiveChipExitCache {
    var category: String? = null
    var query: String? = null
    var method: String? = null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveFiltersChipRow(
    selectedCategory: String?,
    query: String?,
    selectedMethod: String?,
    enabled: Boolean,
    onClearCategory: () -> Unit,
    onClearQuery: () -> Unit,
    onClearMethod: () -> Unit,
) {
    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selectedCategory != null) {
            ActiveDismissibleChip(
                label = stringResource(R.string.recipe_active_category_chip, selectedCategory),
                clearDescription = stringResource(R.string.recipe_clear_category_cd),
                testTag = "recipeActiveCategoryChip",
                enabled = enabled,
                onClick = onClearCategory,
            )
        }

        if (query != null) {
            ActiveDismissibleChip(
                label = stringResource(R.string.recipe_active_query_chip, query),
                clearDescription = stringResource(R.string.recipe_search_clear),
                testTag = "recipeActiveQueryChip",
                enabled = enabled,
                onClick = onClearQuery,
            )
        }

        if (selectedMethod != null) {
            val activeFilter = RecipeCookingMethods.filters.firstOrNull { it.key == selectedMethod }
            val methodLabel = activeFilter?.let { stringResource(it.labelResource()) } ?: selectedMethod
            ActiveDismissibleChip(
                label = stringResource(R.string.recipe_active_method_chip, methodLabel),
                clearDescription = stringResource(R.string.recipe_clear_method_cd),
                testTag = "recipeActiveMethodChip",
                enabled = enabled,
                onClick = onClearMethod,
            )
        }
    }
}

@Composable
private fun ActiveDismissibleChip(
    label: String,
    clearDescription: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = RecipeUiTokens.FilterPillSurface,
        border = BorderStroke(1.dp, RecipeUiTokens.FilterPillBorder),
        modifier =
            Modifier
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.95f)
                .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = RecipeUiTokens.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = clearDescription,
                tint = RecipeUiTokens.InkSecondary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipeShowcaseCard(
    recipe: Recipe,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdropColor = RecipeCategoryIcons.plateBackdropForRecipe(recipe.id)
    val fallbackPainter = painterResource(RecipeCategoryIcons.iconForRecipeFallback(recipe.category))
    val hasVideo = recipe.hasVideo
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(26.dp),
        color = RecipeUiTokens.CardSurface,
        border = BorderStroke(1.dp, RecipeUiTokens.CardBorder),
        shadowElevation = 2.dp,
        modifier =
            modifier
                .fillMaxWidth()
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.975f)
                .testTag("recipeCard_${recipe.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(backdropColor),
            ) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (-16).dp)
                            .requiredSize(194.dp)
                            .shadow(10.dp, CircleShape)
                            .border(3.dp, Color.White, CircleShape)
                            .clip(CircleShape)
                            .background(Color(0xFFFAFDF5)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = recipe.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        fallback = fallbackPainter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                FavoriteCardButton(
                    recipe,
                    Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
                if (recipe.cookingMethod.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = RecipeUiTokens.MethodTagSurface,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 56.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(RecipeCategoryIcons.methodIconRes(recipe.cookingMethod)),
                                contentDescription = null,
                                tint = RecipeUiTokens.InkPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = recipe.cookingMethod,
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                letterSpacing = 0.1.sp,
                                color = RecipeUiTokens.InkPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (hasVideo) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC191C1A),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_recipe_play),
                                contentDescription = null,
                                tint = RecipeUiTokens.PillServingsBg,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = stringResource(R.string.recipe_badge_video),
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp, bottom = 2.dp),
            ) {
                Text(
                    text = recipe.name,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    lineHeight = 23.sp,
                    letterSpacing = (-0.2).sp,
                    color = RecipeUiTokens.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (recipe.description.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = recipe.description,
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        letterSpacing = 0.1.sp,
                        color = RecipeUiTokens.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val hasMetadata =
                    recipe.servings > 0 ||
                        recipe.cookingTimeMinutes > 0 ||
                        !recipe.difficulty.isNullOrBlank()
                if (hasMetadata) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (recipe.servings > 0) {
                            EditorialMetadataPill(
                                backgroundColor = RecipeUiTokens.PillServingsBg,
                                iconRes = R.drawable.ic_recipe_servings,
                                label = stringResource(R.string.recipe_servings_count, recipe.servings),
                            )
                        }
                        if (recipe.cookingTimeMinutes > 0) {
                            EditorialMetadataPill(
                                backgroundColor = RecipeUiTokens.PillTimeBg,
                                iconRes = R.drawable.ic_recipe_clock,
                                label = stringResource(R.string.recipe_minutes, recipe.cookingTimeMinutes),
                            )
                        }
                        recipe.difficulty?.takeIf { it.isNotBlank() }?.let { level ->
                            EditorialMetadataPill(
                                backgroundColor = RecipeUiTokens.PillDifficultyBg,
                                iconRes = R.drawable.ic_recipe_difficulty,
                                label = level,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeCompactGridCard(
    recipe: Recipe,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdropColor = RecipeCategoryIcons.plateBackdropForRecipe(recipe.id)
    val fallbackPainter = painterResource(RecipeCategoryIcons.iconForRecipeFallback(recipe.category))
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(22.dp),
        color = RecipeUiTokens.CardSurface,
        border = BorderStroke(1.dp, RecipeUiTokens.CardBorder),
        shadowElevation = 1.dp,
        modifier =
            modifier
                .pressScaleAnimation(interactionSource = interactionSource, pressedScale = 0.975f)
                .testTag("recipeGridCard_${recipe.id}"),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(backdropColor),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(104.dp)
                            .shadow(6.dp, CircleShape)
                            .border(2.5.dp, Color.White, CircleShape)
                            .clip(CircleShape)
                            .background(Color(0xFFFAFDF5)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = recipe.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        fallback = fallbackPainter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                FavoriteCardButton(recipe, Modifier.align(Alignment.TopEnd).padding(4.dp))
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = recipe.name,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                color = RecipeUiTokens.InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.weight(1f))

            if (recipe.cookingTimeMinutes > 0 || !recipe.difficulty.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (recipe.cookingTimeMinutes > 0) {
                        EditorialMetadataPill(
                            backgroundColor = RecipeUiTokens.PillTimeBg,
                            iconRes = R.drawable.ic_recipe_clock,
                            label = stringResource(R.string.recipe_minutes, recipe.cookingTimeMinutes),
                            compact = true,
                        )
                    }
                    recipe.difficulty?.takeIf { it.isNotBlank() }?.let { level ->
                        EditorialMetadataPill(
                            backgroundColor = RecipeUiTokens.PillDifficultyBg,
                            iconRes = R.drawable.ic_recipe_difficulty,
                            label = level,
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorialMetadataPill(
    backgroundColor: Color,
    iconRes: Int,
    label: String,
    compact: Boolean = false,
) {
    Surface(
        shape = CircleShape,
        color = backgroundColor,
    ) {
        Row(
            modifier =
                Modifier.padding(
                    horizontal = if (compact) 8.dp else 10.dp,
                    vertical = if (compact) 4.dp else 5.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = RecipeUiTokens.InkPrimary,
                modifier = Modifier.size(if (compact) 12.dp else 14.dp),
            )
            Text(
                text = label,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = if (compact) 14.sp else 16.sp,
                letterSpacing = 0.1.sp,
                color = RecipeUiTokens.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MethodFilterBottomSheet(
    selectedMethod: String,
    onMethodSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RecipeUiTokens.FilterSheetSurface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.recipe_filter_sheet_title),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = RecipeUiTokens.InkPrimary,
                )
                TextButton(
                    onClick = { onMethodSelected(RecipeCookingMethods.ALL) },
                    enabled = selectedMethod != RecipeCookingMethods.ALL,
                ) {
                    Text(
                        text = stringResource(R.string.recipe_filter_reset),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color =
                            if (selectedMethod != RecipeCookingMethods.ALL) {
                                RecipeUiTokens.DeepPine
                            } else {
                                RecipeUiTokens.InkMuted
                            },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecipeCookingMethods.filters.forEach { method ->
                    val isSelected = selectedMethod == method.key
                    val chipInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { onMethodSelected(method.key) },
                        interactionSource = chipInteraction,
                        shape = CircleShape,
                        color = if (isSelected) RecipeUiTokens.InkPrimary else Color.White,
                        border =
                            if (isSelected) {
                                null
                            } else {
                                BorderStroke(1.dp, RecipeUiTokens.FilterPillBorder)
                            },
                        modifier =
                            Modifier
                                .pressScaleAnimation(interactionSource = chipInteraction, pressedScale = 0.95f)
                                .testTag("recipeMethodSheetChip_${method.key}"),
                    ) {
                        Text(
                            text = stringResource(method.labelResource()),
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = if (isSelected) Color.White else RecipeUiTokens.InkPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun RecipeSkeletonCard(
    index: Int,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val pulseAlpha: () -> Float =
        if (!isInspection) {
            val transition = rememberInfiniteTransition(label = "RecipeSkeletonPulse")
            val alphaState =
                transition.animateFloat(
                    initialValue = 0.45f,
                    targetValue = 0.85f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(850, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "RecipeSkeletonAlpha",
                )
            ({ alphaState.value })
        } else {
            ({ 0.7f })
        }

    val backdrop = RecipeUiTokens.PlateBackdrops[index % RecipeUiTokens.PlateBackdrops.size]
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = RecipeUiTokens.CardSurface,
        border = BorderStroke(1.dp, RecipeUiTokens.CardBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .graphicsLayer { alpha = pulseAlpha() }
                        .clip(RoundedCornerShape(18.dp))
                        .background(backdrop.copy(alpha = 0.55f)),
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.65f)
                        .height(18.dp)
                        .graphicsLayer { alpha = pulseAlpha() }
                        .clip(CircleShape)
                        .background(RecipeUiTokens.SkeletonLight),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.88f)
                        .height(14.dp)
                        .graphicsLayer { alpha = pulseAlpha() }
                        .clip(CircleShape)
                        .background(RecipeUiTokens.SkeletonLight),
            )
        }
    }
}

@Composable
private fun EmptyState(
    query: String,
    hasActiveFilters: Boolean,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = RecipeUiTokens.CardSurface,
            border = BorderStroke(1.dp, RecipeUiTokens.CardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.cat_recipe_all),
                    contentDescription = null,
                    modifier = Modifier.size(84.dp),
                )
                Text(
                    text =
                        if (query.isBlank()) {
                            stringResource(R.string.recipe_empty)
                        } else {
                            stringResource(R.string.recipe_empty_query, query)
                        },
                    textAlign = TextAlign.Center,
                    fontFamily = BodyFontFamily,
                    fontSize = 15.sp,
                    color = RecipeUiTokens.InkPrimary,
                )
                if (hasActiveFilters) {
                    val interactionSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = onClearFilters,
                        interactionSource = interactionSource,
                        shape = CircleShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = RecipeUiTokens.InkPrimary,
                                contentColor = Color.White,
                            ),
                        modifier =
                            Modifier.pressScaleAnimation(
                                interactionSource = interactionSource,
                                pressedScale = 0.95f,
                            ),
                    ) {
                        Text(
                            text = stringResource(R.string.recipe_clear_filters),
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorState(
    message: UiText,
    onAction: () -> Unit,
    actionLabel: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = RecipeUiTokens.CardSurface,
            border = BorderStroke(1.dp, RecipeUiTokens.CardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = message.asString(),
                    textAlign = TextAlign.Center,
                    fontFamily = BodyFontFamily,
                    fontSize = 15.sp,
                    color = RecipeUiTokens.InkPrimary,
                )
                val interactionSource = remember { MutableInteractionSource() }
                Button(
                    onClick = onAction,
                    interactionSource = interactionSource,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = RecipeUiTokens.InkPrimary,
                            contentColor = Color.White,
                        ),
                    modifier =
                        Modifier.pressScaleAnimation(
                            interactionSource = interactionSource,
                            pressedScale = 0.95f,
                        ),
                ) {
                    Text(
                        text = stringResource(actionLabel),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private fun defaultTotalCount(state: RecipeUiState): Int =
    when (state) {
        is RecipeUiState.Content -> state.recipes.size
        is RecipeUiState.LoadingMore -> state.recipes.size
        is RecipeUiState.PaginationError -> state.recipes.size
        else -> 0
    }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun RecipeScreenPreview() {
    FridgeWiseTheme {
        RecipeScreen(
            state =
                RecipeUiState.Content(
                    listOf(
                        Recipe(
                            id = "preview-1",
                            name = "Cá kho tộ",
                            category = "Cá",
                            cookingMethod = "Kho",
                            description = "Món ăn đậm đà, phù hợp cho bữa cơm gia đình.",
                            servings = 4,
                            cookingTimeMinutes = 35,
                            difficulty = "Dễ",
                            videoId = "abc",
                        ),
                        Recipe(
                            id = "preview-2",
                            name = "Gà nướng mật ong",
                            category = "Thịt gà",
                            cookingMethod = "Nướng",
                            description = "Da gà vàng giòn thơm lừng mật ong và tỏi băm.",
                            servings = 3,
                            cookingTimeMinutes = 40,
                            difficulty = "Trung bình",
                        ),
                    ),
                    hasMore = false,
                ),
            query = "",
            selectedMethod = RecipeCookingMethods.ALL,
            onQueryChange = {},
            onMethodSelected = {},
            onLoadMore = {},
            onRetry = {},
            categories =
                listOf(
                    RecipeCategory("Thịt gà", 26, null, emptyList()),
                    RecipeCategory("Cá", 22, null, emptyList()),
                    RecipeCategory("Mực/Bạch tuộc", 21, null, emptyList()),
                ),
            totalCount = 218,
            isCategoriesVisible = true,
        )
    }
}

private fun RecipeCookingMethod.labelResource(): Int =
    when (key) {
        RecipeCookingMethods.ALL -> R.string.recipe_method_all
        "Canh/Súp" -> R.string.recipe_method_soup
        "Chiên" -> R.string.recipe_method_fried
        "Gỏi/Trộn" -> R.string.recipe_method_salad
        "Hấp/Tiềm" -> R.string.recipe_method_steamed
        "Hầm" -> R.string.recipe_method_stewed
        "Kho" -> R.string.recipe_method_braised
        "Lẩu" -> R.string.recipe_method_hotpot
        "Món xào" -> R.string.recipe_method_stir_fried
        "Nướng" -> R.string.recipe_method_grilled
        "Om/Rim" -> R.string.recipe_method_simmered
        "Quay/Rôti" -> R.string.recipe_method_roasted
        else -> error("Unknown recipe method key: $key")
    }
