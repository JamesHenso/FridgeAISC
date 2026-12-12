package com.fridgewise.app.feature.recipe.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.ingredient.resolveIngredientArtwork
import com.fridgewise.app.feature.recipe.RecipeCategoryIcons
import com.fridgewise.app.feature.recipe.RecipeUiTokens
import com.fridgewise.app.feature.recipe.domain.IngredientQuantityFormatter
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailabilityItem
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import com.fridgewise.app.feature.recipe.favorites.LocalFavorites
import com.fridgewise.app.feature.recipe.favorites.favoriteButtonLabel
import com.fridgewise.app.feature.recipe.favorites.favoriteMutationError
import com.fridgewise.app.ui.theme.BodyFontFamily
import com.fridgewise.app.ui.theme.DisplayFontFamily
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import kotlinx.coroutines.launch

@Composable
fun RecipeDetailRoute(
    onBack: () -> Unit,
    viewModel: RecipeDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favorites = LocalFavorites.current
    val content = state as? RecipeDetailUiState.Content
    val isFavorite = content?.let { favorites?.state?.contains(it.recipe.id) }
    val canRetryFavorite = isFavorite == null && favorites?.state?.statusError != null && !favorites.state.isLoadingIds
    val snackbar = remember { SnackbarHostState() }
    val onFavoriteError = favoriteMutationError(snackbar)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    RecipeDetailScreen(
        state =
            if (content != null) {
                content.copy(
                    isFavorite = isFavorite == true,
                    isFavoriteUpdating = favorites?.state?.pendingRecipeIds?.contains(content.recipe.id) == true,
                )
            } else {
                state
            },
        onBack = onBack,
        onRetry = viewModel::retry,
        onToggleFavorite = {
            if (content != null && isFavorite != null) {
                favorites?.setFavorite?.invoke(content.recipe, !isFavorite, onFavoriteError)
            } else if (canRetryFavorite) {
                favorites?.refreshStatus?.invoke()
            }
        },
        onToggleIngredient = viewModel::toggleIngredient,
        onToggleStep = viewModel::toggleStep,
        onServingsChange = viewModel::setServings,
        onSelectTab = viewModel::selectTab,
        onRetryPantry = viewModel::retryPantry,
        favoriteStatusKnown = isFavorite != null,
        canRetryFavorite = canRetryFavorite,
        snackbarHostState = snackbar,
    )
}

@Composable
fun RecipeDetailScreen(
    state: RecipeDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleIngredient: (String) -> Unit,
    onToggleStep: (Int) -> Unit,
    onServingsChange: (Int) -> Unit,
    onSelectTab: (PantryTab) -> Unit,
    onRetryPantry: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    favoriteStatusKnown: Boolean = true,
    canRetryFavorite: Boolean = false,
) {
    val scrollState = rememberScrollState()
    val isContent = state is RecipeDetailUiState.Content
    val titleThresholdPx = with(LocalDensity.current) { 210.dp.roundToPx() }
    val showScrolledTitle by remember(titleThresholdPx, isContent) {
        derivedStateOf {
            isContent && scrollState.value > titleThresholdPx
        }
    }
    val topBarBg by animateColorAsState(
        targetValue = if (showScrolledTitle) RecipeUiTokens.DetailBgTop.copy(alpha = 0.96f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "DetailTopBarBg",
    )

    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    val videoOpenError = stringResource(R.string.recipe_detail_video_open_error)
    val openVideoUrl: (String) -> Unit = { rawUrl ->
        val safeUrl = rawUrl.trim()
        val isHttp =
            safeUrl.startsWith("https://", ignoreCase = true) || safeUrl.startsWith("http://", ignoreCase = true)
        if (!isHttp) {
            coroutineScope.launch { snackbarHostState.showSnackbar(videoOpenError) }
        } else {
            try {
                uriHandler.openUri(safeUrl)
            } catch (_: Exception) {
                coroutineScope.launch { snackbarHostState.showSnackbar(videoOpenError) }
            }
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val gradient =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    RecipeUiTokens.DetailBgTop,
                                    RecipeUiTokens.DetailBgMid,
                                    RecipeUiTokens.DetailBgBottom,
                                ),
                        )
                    onDrawBehind { drawRect(brush = gradient) }
                },
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
            topBar = {
                val contentState = state as? RecipeDetailUiState.Content
                DetailTopBar(
                    title = contentState?.recipe?.name.orEmpty(),
                    showTitle = showScrolledTitle,
                    backgroundColor = topBarBg,
                    showFavorite = contentState != null,
                    isFavorite = contentState?.isFavorite?.takeIf { favoriteStatusKnown },
                    canRetryFavorite = canRetryFavorite,
                    isFavoriteUpdating = contentState?.isFavoriteUpdating == true,
                    onBack = onBack,
                    onToggleFavorite = onToggleFavorite,
                )
            },
        ) { innerPadding ->
            when (state) {
                RecipeDetailUiState.Loading -> {
                    DetailLoadingSkeleton(topPadding = innerPadding.calculateTopPadding())
                }

                is RecipeDetailUiState.Error -> {
                    DetailErrorState(
                        message = state.message,
                        onRetry = onRetry,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding())
                                .navigationBarsPadding(),
                    )
                }

                RecipeDetailUiState.NotFound -> {
                    DetailNotFoundState(
                        onBack = onBack,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding())
                                .navigationBarsPadding(),
                    )
                }

                is RecipeDetailUiState.Content -> {
                    DetailContentBody(
                        state = state,
                        scrollState = scrollState,
                        topPadding = innerPadding.calculateTopPadding(),
                        onWatchVideo = openVideoUrl,
                        onToggleIngredient = onToggleIngredient,
                        onToggleStep = onToggleStep,
                        onServingsChange = onServingsChange,
                        onSelectTab = onSelectTab,
                        onRetryPantry = onRetryPantry,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTopBar(
    title: String,
    showTitle: Boolean,
    backgroundColor: Color,
    showFavorite: Boolean,
    isFavorite: Boolean?,
    canRetryFavorite: Boolean,
    isFavoriteUpdating: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val heartScale = remember { Animatable(1f) }
    val isInspection = LocalInspectionMode.current
    var previousShowFavorite by remember { mutableStateOf(showFavorite) }
    var previousFavorite by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(showFavorite, isFavorite) {
        if (previousShowFavorite && showFavorite && previousFavorite != isFavorite && !isInspection) {
            heartScale.snapTo(0.8f)
            heartScale.animateTo(
                targetValue = 1f,
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
            )
        }
        previousShowFavorite = showFavorite
        previousFavorite = isFavorite
    }

    val hairlineColor by animateColorAsState(
        targetValue = if (showTitle) RecipeUiTokens.InkPrimary.copy(alpha = 0.08f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "DetailTopBarHairline",
    )

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(backgroundColor),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ).heightIn(min = 56.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val backDesc = stringResource(R.string.recipe_detail_back)
            IconButton(
                onClick = onBack,
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("recipeDetailBack")
                        .semantics { contentDescription = backDesc },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_recipe_back),
                    contentDescription = null,
                    tint = RecipeUiTokens.InkPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }

            Box(
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showTitle && title.isNotBlank(),
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140)),
                ) {
                    Text(
                        text = title,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = RecipeUiTokens.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("recipeDetailTopBarTitle"),
                    )
                }
            }

            if (showFavorite) {
                val favoriteDesc = stringResource(favoriteButtonLabel(isFavorite, isFavoriteUpdating, canRetryFavorite))
                IconButton(
                    onClick = onToggleFavorite,
                    enabled = !isFavoriteUpdating && (isFavorite != null || canRetryFavorite),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("recipeDetailFavorite")
                            .semantics { contentDescription = favoriteDesc },
                ) {
                    if (isFavoriteUpdating) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            painter =
                                painterResource(
                                    if (isFavorite == true) {
                                        R.drawable.ic_recipe_heart_filled
                                    } else {
                                        R.drawable.ic_recipe_heart_outline
                                    },
                                ),
                            contentDescription = null,
                            tint =
                                when (isFavorite) {
                                    true -> RecipeUiTokens.FavoriteRed
                                    false -> RecipeUiTokens.InkPrimary
                                    null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                },
                            modifier =
                                Modifier
                                    .size(24.dp)
                                    .graphicsLayer {
                                        val s = heartScale.value
                                        scaleX = s
                                        scaleY = s
                                    },
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }
        HorizontalDivider(thickness = 1.dp, color = hairlineColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContentBody(
    state: RecipeDetailUiState.Content,
    scrollState: ScrollState,
    topPadding: androidx.compose.ui.unit.Dp,
    onWatchVideo: (String) -> Unit,
    onToggleIngredient: (String) -> Unit,
    onToggleStep: (Int) -> Unit,
    onServingsChange: (Int) -> Unit,
    onSelectTab: (PantryTab) -> Unit,
    onRetryPantry: () -> Unit,
) {
    val recipe = state.recipe
    val fallbackPainter = painterResource(RecipeCategoryIcons.iconForRecipeFallback(recipe.category))
    val displayIngredients =
        remember(recipe.ingredientItems, recipe.ingredients) {
            if (recipe.ingredientItems.isNotEmpty()) {
                recipe.ingredientItems
            } else {
                recipe.ingredients.mapIndexed { index, name ->
                    RecipeIngredientItem(id = "legacy_$index", name = name, sortOrder = index)
                }
            }
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = topPadding + 4.dp),
    ) {
        // Hero circular dish photo + optional floating "Xem video" pill
        Box(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.width(276.dp).height(256.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(252.dp)
                            .shadow(14.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(2.5.dp, RecipeUiTokens.InkPrimary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = recipe.imageUrl,
                        contentDescription = recipe.name,
                        contentScale = ContentScale.Crop,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        fallback = fallbackPainter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                recipe.resolvedVideoUrl()?.let { url ->
                    Surface(
                        onClick = { onWatchVideo(url) },
                        shape = CircleShape,
                        color = RecipeUiTokens.InkPrimary,
                        shadowElevation = 6.dp,
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 4.dp, bottom = 2.dp)
                                .heightIn(min = 38.dp)
                                .testTag("recipeDetailWatchVideo"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_recipe_play),
                                contentDescription = null,
                                tint = RecipeUiTokens.PillServingsBg,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.recipe_detail_watch_video),
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        ) {
            if (recipe.category.isNotBlank() || recipe.cookingMethod.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (recipe.category.isNotBlank()) {
                        EyebrowPill(label = recipe.category)
                    }
                    if (recipe.cookingMethod.isNotBlank()) {
                        EyebrowPill(label = recipe.cookingMethod)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Text(
                text = recipe.name,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.4).sp,
                color = RecipeUiTokens.InkPrimary,
            )

            if (recipe.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = recipe.description,
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.1.sp,
                    color = Color(0xFF2E3532),
                )
            }

            Spacer(Modifier.height(18.dp))
            DetailSummaryTable(recipe = recipe, selectedServings = state.servings)

            if (displayIngredients.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                DetailIngredientsSection(
                    items = displayIngredients,
                    checkedIds = state.checkedIngredientIds,
                    onToggleIngredient = onToggleIngredient,
                    pantry = state.pantry,
                    selectedTab = state.selectedTab,
                    scaleFactor = state.scaleFactor,
                    baseServings = state.baseServings,
                    servings = state.servings,
                    onServingsChange = onServingsChange,
                    onSelectTab = onSelectTab,
                    onRetryPantry = onRetryPantry,
                )
            }

            if (recipe.preparation.isNotBlank()) {
                Spacer(Modifier.height(22.dp))
                DetailPreparationSection(preparation = recipe.preparation)
            }

            if (recipe.instructions.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                DetailInstructionsSection(
                    instructions = recipe.instructions,
                    completedStepIndices = state.completedStepIndices,
                    onToggleStep = onToggleStep,
                )
            }

            if (recipe.servingText.isNotBlank()) {
                Spacer(Modifier.height(22.dp))
                DetailServingSection(servingText = recipe.servingText)
            }
        }

        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

@Composable
private fun EyebrowPill(label: String) {
    Surface(
        shape = CircleShape,
        color = RecipeUiTokens.DetailCardSurface,
    ) {
        Text(
            text = label,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = RecipeUiTokens.InkSecondary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun DetailSummaryTable(
    recipe: Recipe,
    selectedServings: Int?,
) {
    val emptyDash = stringResource(R.string.recipe_detail_stat_empty)
    val servings = selectedServings ?: recipe.servings
    val servingsValue =
        if (servings > 0) {
            stringResource(R.string.recipe_servings_count, servings)
        } else {
            emptyDash
        }
    val timeValue =
        if (recipe.cookingTimeMinutes > 0) {
            stringResource(R.string.recipe_minutes, recipe.cookingTimeMinutes)
        } else {
            emptyDash
        }
    val difficultyValue = recipe.difficulty?.takeIf { it.isNotBlank() } ?: emptyDash

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .border(1.2.dp, RecipeUiTokens.DetailTableBorder)
                .background(RecipeUiTokens.DetailTableFill),
    ) {
        SummaryTableCell(
            label = stringResource(R.string.recipe_detail_stat_servings),
            value = servingsValue,
            modifier = Modifier.weight(1f),
        )
        VerticalDivider(
            thickness = 1.2.dp,
            color = RecipeUiTokens.DetailTableBorder,
            modifier = Modifier.fillMaxHeight(),
        )
        SummaryTableCell(
            label = stringResource(R.string.recipe_detail_stat_time),
            value = timeValue,
            modifier = Modifier.weight(1f),
        )
        VerticalDivider(
            thickness = 1.2.dp,
            color = RecipeUiTokens.DetailTableBorder,
            modifier = Modifier.fillMaxHeight(),
        )
        SummaryTableCell(
            label = stringResource(R.string.recipe_detail_stat_difficulty),
            value = difficultyValue,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryTableCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            color = Color(0xFF464E4A),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.2).sp,
            color = RecipeUiTokens.InkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailIngredientsSection(
    items: List<RecipeIngredientItem>,
    checkedIds: Set<String>,
    onToggleIngredient: (String) -> Unit,
    pantry: PantryState,
    selectedTab: PantryTab?,
    scaleFactor: Double,
    baseServings: Int?,
    servings: Int?,
    onServingsChange: (Int) -> Unit,
    onSelectTab: (PantryTab) -> Unit,
    onRetryPantry: () -> Unit,
) {
    val ready = pantry as? PantryState.Ready
    val headerCounter = PantryBucketing.headerCounter(items, ready?.itemsById, checkedIds)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.cat_recipe_leafy_veg),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(R.string.recipe_detail_ingredients_title),
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
            color = RecipeUiTokens.InkPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text =
                when (val counter = headerCounter) {
                    is PantryBucketing.HeaderCounter.HaveCount -> {
                        stringResource(
                            R.string.recipe_pantry_have_counter,
                            counter.have,
                            counter.total,
                        )
                    }

                    is PantryBucketing.HeaderCounter.Prepared -> {
                        stringResource(
                            R.string.recipe_pantry_prepared_counter,
                            counter.done,
                            counter.total,
                        )
                    }
                },
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = RecipeUiTokens.InkSecondary,
            modifier = Modifier.testTag("recipeIngredientsHeaderCounter"),
        )
    }

    Spacer(Modifier.height(10.dp))

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = RecipeUiTokens.DetailCardSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val hasControls =
                (baseServings != null && servings != null) || ready != null || pantry !is PantryState.Ready
            if (hasControls) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 14.dp),
                ) {
                    if (baseServings != null && servings != null) {
                        ServingsStepper(
                            servings = servings,
                            maxServings = maxOf(20, baseServings),
                            onServingsChange = onServingsChange,
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    if (ready != null) {
                        val (haveItems, needItems) = PantryBucketing.split(items, ready.itemsById)
                        val effectiveTab = selectedTab ?: PantryBucketing.defaultTab(items, ready.itemsById)
                        PantryTabs(
                            haveCount = haveItems.size,
                            needCount = needItems.size,
                            selectedTab = effectiveTab,
                            onSelectTab = onSelectTab,
                        )
                        if (ready.isRefreshing) {
                            LinearProgressIndicator(
                                color = RecipeUiTokens.BrandEmerald,
                                trackColor = RecipeUiTokens.InkPrimary.copy(alpha = 0.08f),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                        .height(2.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        if (effectiveTab == PantryTab.NEED && needItems.isNotEmpty()) {
                            val (doneCount, needCount) =
                                PantryBucketing.progress(items, ready.itemsById, checkedIds)
                            Text(
                                text =
                                    stringResource(
                                        R.string.recipe_pantry_prepared_counter,
                                        doneCount,
                                        needCount,
                                    ),
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp,
                                color = RecipeUiTokens.InkSecondary,
                                modifier =
                                    Modifier
                                        .padding(bottom = 4.dp)
                                        .testTag("recipeNeedPrepProgress"),
                            )
                        }
                    } else {
                        when (pantry) {
                            is PantryState.Error -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = pantry.message.asString(),
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = RecipeUiTokens.InkSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = stringResource(R.string.recipe_retry),
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        color = RecipeUiTokens.DeepPine,
                                        modifier =
                                            Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable(onClick = onRetryPantry)
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("recipePantryRetry"),
                                    )
                                }
                            }

                            PantryState.Loading -> {
                                PantryInfoLine(text = stringResource(R.string.recipe_pantry_loading))
                            }

                            PantryState.NoActiveFridge -> {
                                PantryInfoLine(text = stringResource(R.string.recipe_pantry_no_fridge))
                            }

                            else -> {
                                Unit
                            }
                        }
                    }
                }
            }

            if (ready != null) {
                val (haveItems, needItems) = PantryBucketing.split(items, ready.itemsById)
                val effectiveTab = selectedTab ?: PantryBucketing.defaultTab(items, ready.itemsById)
                val visibleItems = if (effectiveTab == PantryTab.HAVE) haveItems else needItems
                if (visibleItems.isEmpty()) {
                    Text(
                        text =
                            stringResource(
                                if (effectiveTab == PantryTab.HAVE) {
                                    R.string.recipe_pantry_empty_have
                                } else {
                                    R.string.recipe_pantry_empty_need
                                },
                            ),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = RecipeUiTokens.InkSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                } else {
                    IngredientRows(
                        items = visibleItems,
                        checkedIds = checkedIds,
                        onToggleIngredient = onToggleIngredient,
                        scaleFactor = scaleFactor,
                        availabilityById = ready.itemsById,
                        showTicks = effectiveTab == PantryTab.NEED,
                    )
                }
            } else {
                IngredientRows(
                    items = items,
                    checkedIds = checkedIds,
                    onToggleIngredient = onToggleIngredient,
                    scaleFactor = scaleFactor,
                    availabilityById = emptyMap(),
                    showTicks = true,
                )
            }
        }
    }
}

@Composable
private fun PantryInfoLine(text: String) {
    Text(
        text = text,
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = RecipeUiTokens.InkSecondary,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    )
}

@Composable
private fun ServingsStepper(
    servings: Int,
    maxServings: Int,
    onServingsChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.recipe_detail_servings_label),
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            color = RecipeUiTokens.InkSecondary,
            modifier = Modifier.weight(1f),
        )
        StepperButton(
            label = "−",
            contentDescription = stringResource(R.string.recipe_detail_servings_decrease),
            enabled = servings > 1,
            onClick = { onServingsChange(servings - 1) },
            testTag = "recipeDetailServingsMinus",
        )
        Text(
            text = stringResource(R.string.recipe_servings_count, servings),
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = RecipeUiTokens.InkPrimary,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .width(76.dp)
                    .testTag("recipeDetailServingsValue"),
        )
        StepperButton(
            label = "+",
            contentDescription = stringResource(R.string.recipe_detail_servings_increase),
            enabled = servings < maxServings,
            onClick = { onServingsChange(servings + 1) },
            testTag = "recipeDetailServingsPlus",
        )
    }
}

@Composable
private fun StepperButton(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(
                    width = 1.2.dp,
                    color =
                        if (enabled) {
                            RecipeUiTokens.InkPrimary
                        } else {
                            RecipeUiTokens.InkMuted.copy(alpha = 0.4f)
                        },
                    shape = CircleShape,
                ).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag(testTag)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            color = if (enabled) RecipeUiTokens.InkPrimary else RecipeUiTokens.InkMuted.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun PantryTabs(
    haveCount: Int,
    needCount: Int,
    selectedTab: PantryTab,
    onSelectTab: (PantryTab) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.dp,
                    color = RecipeUiTokens.InkPrimary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(14.dp),
                ),
    ) {
        PantryTabSegment(
            text = stringResource(R.string.recipe_pantry_tab_have, haveCount),
            selected = selectedTab == PantryTab.HAVE,
            onClick = { onSelectTab(PantryTab.HAVE) },
            testTag = "recipePantryTabHave",
            modifier = Modifier.weight(1f),
        )
        VerticalDivider(
            thickness = 1.dp,
            color = RecipeUiTokens.InkPrimary.copy(alpha = 0.25f),
            modifier = Modifier.fillMaxHeight(),
        )
        PantryTabSegment(
            text = stringResource(R.string.recipe_pantry_tab_need, needCount),
            selected = selectedTab == PantryTab.NEED,
            onClick = { onSelectTab(PantryTab.NEED) },
            testTag = "recipePantryTabNeed",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PantryTabSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .background(
                    if (selected) {
                        RecipeUiTokens.DetailServingCardBg
                    } else {
                        Color.Transparent
                    },
                ).clickable(
                    role = Role.Tab,
                    onClick = onClick,
                ).semantics {
                    this.selected = selected
                }.testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = BodyFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 14.sp,
            color = if (selected) RecipeUiTokens.InkPrimary else RecipeUiTokens.InkSecondary,
        )
    }
}

private fun displayUnit(baseUnit: String?): String =
    when (baseUnit) {
        "pcs" -> "cái"
        else -> baseUnit.orEmpty()
    }

@Composable
private fun ingredientNote(
    item: RecipeIngredientItem,
    availability: IngredientAvailabilityItem?,
): Pair<String, Color>? {
    if (availability == null) return null
    val needColor = MaterialTheme.colorScheme.error
    return when (availability.availability) {
        IngredientAvailability.POSSIBLY_AVAILABLE -> {
            stringResource(R.string.recipe_pantry_note_unclear) to RecipeUiTokens.InkMuted
        }

        IngredientAvailability.INSUFFICIENT -> {
            val available = availability.availableQtyBase
            val missing = availability.missingQtyBase
            val unit = displayUnit(availability.baseUnit)
            if (available != null && missing != null && unit.isNotBlank()) {
                stringResource(
                    R.string.recipe_pantry_note_insufficient,
                    IngredientQuantityFormatter.formatBase(available, unit),
                    IngredientQuantityFormatter.formatBase(missing, unit),
                ) to needColor
            } else {
                stringResource(R.string.recipe_pantry_note_unclear) to RecipeUiTokens.InkMuted
            }
        }

        IngredientAvailability.MISSING -> {
            stringResource(
                if (availability.expiredInFridge) {
                    R.string.recipe_pantry_note_expired
                } else {
                    R.string.recipe_pantry_note_missing
                },
            ) to needColor
        }

        IngredientAvailability.AVAILABLE -> {
            null
        }
    }
}

@Composable
private fun IngredientThumbFallback(artworkRes: Int) {
    Box(modifier = Modifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(artworkRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun IngredientRows(
    items: List<RecipeIngredientItem>,
    checkedIds: Set<String>,
    onToggleIngredient: (String) -> Unit,
    scaleFactor: Double,
    availabilityById: Map<String, IngredientAvailabilityItem>,
    showTicks: Boolean,
) {
    items.forEachIndexed { index, item ->
        val resolvedArtwork =
            resolveIngredientArtwork(
                name = item.name,
                imageAsset = item.imageAsset,
                category = item.category,
            )
        val fallbackArtworkRes =
            if (resolvedArtwork == R.drawable.ic_recipe_ingredients) {
                R.drawable.cat_recipe_default
            } else {
                resolvedArtwork
            }
        val isChecked = item.id in checkedIds
        val qtyText =
            IngredientQuantityFormatter.format(item, scaleFactor)
                ?: stringResource(R.string.recipe_ingredient_estimate)
        val note = ingredientNote(item, availabilityById[item.id])
        val checkedStateText =
            stringResource(
                if (isChecked) {
                    R.string.recipe_detail_ingredient_checked
                } else {
                    R.string.recipe_detail_ingredient_unchecked
                },
            )
        val checkboxBg by animateColorAsState(
            targetValue = if (isChecked) RecipeUiTokens.BrandEmerald else Color.Transparent,
            animationSpec = tween(160),
            label = "IngredientCheckBg",
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(
                        if (showTicks) {
                            Modifier
                                .clickable(
                                    role = Role.Checkbox,
                                    onClick = { onToggleIngredient(item.id) },
                                ).semantics {
                                    stateDescription = checkedStateText
                                }
                        } else {
                            Modifier
                        },
                    ).padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("recipeIngredientRow_${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(RecipeUiTokens.DetailServingCardBg),
                contentAlignment = Alignment.Center,
            ) {
                if (item.imageUrl.isNullOrBlank()) {
                    IngredientThumbFallback(fallbackArtworkRes)
                } else {
                    SubcomposeAsyncImage(
                        model = item.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        loading = { IngredientThumbFallback(fallbackArtworkRes) },
                        error = { IngredientThumbFallback(fallbackArtworkRes) },
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.1.sp,
                    color = if (isChecked) RecipeUiTokens.InkMuted else RecipeUiTokens.InkPrimary,
                    textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                )
                if (note != null) {
                    Text(
                        text = note.first,
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = if (isChecked) RecipeUiTokens.InkMuted else note.second,
                        modifier = Modifier.testTag("recipeIngredientNote_${item.id}"),
                    )
                }
            }

            Text(
                text = qtyText,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = if (isChecked) RecipeUiTokens.InkMuted else RecipeUiTokens.InkSecondary,
                textAlign = TextAlign.End,
            )

            if (showTicks) {
                Box(
                    modifier =
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(checkboxBg)
                            .border(
                                width = 1.6.dp,
                                color =
                                    if (isChecked) {
                                        RecipeUiTokens.BrandEmerald
                                    } else {
                                        RecipeUiTokens.InkMuted
                                    },
                                shape = CircleShape,
                            ).testTag("recipeIngredientTick_${item.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isChecked) {
                        Icon(
                            painter = painterResource(R.drawable.ic_recipe_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        if (index < items.lastIndex) {
            HorizontalDivider(
                thickness = 1.dp,
                color = RecipeUiTokens.InkPrimary.copy(alpha = 0.08f),
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
    }
}

@Composable
private fun DetailPreparationSection(preparation: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_recipe_prep),
            contentDescription = null,
            tint = RecipeUiTokens.InkPrimary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.recipe_detail_prep_title),
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
            color = RecipeUiTokens.InkPrimary,
        )
    }

    Spacer(Modifier.height(10.dp))

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RecipeUiTokens.DetailCardSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = preparation,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.5.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.1.sp,
            color = RecipeUiTokens.InkPrimary,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun DetailInstructionsSection(
    instructions: List<String>,
    completedStepIndices: Set<Int>,
    onToggleStep: (Int) -> Unit,
) {
    Text(
        text = stringResource(R.string.recipe_detail_instructions_title),
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        color = RecipeUiTokens.InkPrimary,
    )

    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        instructions.forEachIndexed { index, stepText ->
            val isCompleted = index in completedStepIndices
            val stepStateDesc =
                stringResource(
                    if (isCompleted) {
                        R.string.recipe_detail_step_completed
                    } else {
                        R.string.recipe_detail_step_pending
                    },
                )
            val badgeBg by animateColorAsState(
                targetValue = if (isCompleted) RecipeUiTokens.BrandEmerald else RecipeUiTokens.InkPrimary,
                animationSpec = tween(180),
                label = "StepBadgeBg",
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            role = Role.Checkbox,
                            onClick = { onToggleStep(index) },
                        ).semantics { stateDescription = stepStateDesc }
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .padding(top = 1.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isCompleted) {
                        Icon(
                            painter = painterResource(R.drawable.ic_recipe_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Text(
                            text = (index + 1).toString(),
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            lineHeight = 14.sp,
                            color = Color.White,
                        )
                    }
                }

                Text(
                    text = stepText,
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.1.sp,
                    color = if (isCompleted) RecipeUiTokens.InkMuted else RecipeUiTokens.InkPrimary,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DetailServingSection(servingText: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = RecipeUiTokens.DetailServingCardBg,
        border = BorderStroke(1.dp, RecipeUiTokens.DetailServingCardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_recipe_utensils),
                    contentDescription = null,
                    tint = RecipeUiTokens.ForestInk,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.recipe_detail_serving_title),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    color = RecipeUiTokens.ForestInk,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = servingText,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 14.5.sp,
                lineHeight = 22.sp,
                color = RecipeUiTokens.InkPrimary,
            )
        }
    }
}

@Composable
private fun DetailLoadingSkeleton(topPadding: androidx.compose.ui.unit.Dp) {
    val isInspection = LocalInspectionMode.current
    val pulseAlpha: () -> Float =
        if (!isInspection) {
            val transition = rememberInfiniteTransition(label = "DetailSkeletonPulse")
            val alphaState =
                transition.animateFloat(
                    initialValue = 0.45f,
                    targetValue = 0.85f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(850, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "DetailSkeletonAlpha",
                )
            ({ alphaState.value })
        } else {
            ({ 0.7f })
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(top = topPadding + 12.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(252.dp)
                    .graphicsLayer { alpha = pulseAlpha() }
                    .clip(CircleShape)
                    .background(RecipeUiTokens.SkeletonLight),
        )
        Spacer(Modifier.height(22.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(0.7f)
                    .height(28.dp)
                    .graphicsLayer { alpha = pulseAlpha() }
                    .clip(RoundedCornerShape(10.dp))
                    .background(RecipeUiTokens.SkeletonLight),
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .graphicsLayer { alpha = pulseAlpha() }
                    .clip(RoundedCornerShape(10.dp))
                    .background(RecipeUiTokens.SkeletonLight),
        )
        Spacer(Modifier.height(20.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .graphicsLayer { alpha = pulseAlpha() }
                    .clip(RoundedCornerShape(20.dp))
                    .background(RecipeUiTokens.SkeletonLight),
        )
    }
}

@Composable
private fun DetailErrorState(
    message: UiText,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = RecipeUiTokens.DetailCardSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = message.asString(),
                    fontFamily = BodyFontFamily,
                    fontSize = 15.sp,
                    color = RecipeUiTokens.InkPrimary,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onRetry,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = RecipeUiTokens.InkPrimary,
                            contentColor = Color.White,
                        ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.recipe_retry),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailNotFoundState(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = RecipeUiTokens.DetailCardSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.recipe_detail_not_found),
                    fontFamily = BodyFontFamily,
                    fontSize = 15.sp,
                    color = RecipeUiTokens.InkPrimary,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onBack,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = RecipeUiTokens.InkPrimary,
                            contentColor = Color.White,
                        ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("recipeDetailNotFound"),
                ) {
                    Text(
                        text = stringResource(R.string.recipe_detail_back),
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Preview(name = "Recipe Detail · Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun RecipeDetailPreview() {
    FridgeWiseTheme {
        RecipeDetailScreen(
            state =
                RecipeDetailUiState.Content(
                    recipe =
                        Recipe(
                            id = "preview-detail",
                            name = "Cá hồi áp chảo sốt bơ chanh",
                            category = "Cá",
                            cookingMethod = "Chiên",
                            description = "Miếng cá hồi da giòn tan kết hợp sốt bơ chanh thơm dịu.",
                            servings = 2,
                            cookingTimeMinutes = 25,
                            difficulty = "Dễ",
                            videoUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                            preparation = "Thấm khô phi lê cá hồi, rắc nhẹ muối tiêu lên hai mặt.",
                            instructions =
                                listOf(
                                    "Làm nóng chảo với dầu ô liu ở lửa vừa.",
                                    "Áp chảo mặt da trước 4 phút đến khi vàng giòn.",
                                    "Thêm bơ lạt, tỏi và nước cốt chanh rưới đều lên cá.",
                                ),
                            servingText = "Thưởng thức nóng kèm măng tây nướng hoặc khoai tây nghiền.",
                            ingredientItems =
                                listOf(
                                    RecipeIngredientItem("1", "Phi lê cá hồi", "300", "g", false, 1),
                                    RecipeIngredientItem("2", "Bơ lạt", "20", "g", false, 2),
                                    RecipeIngredientItem("3", "Tiêu đen", null, null, true, 3),
                                ),
                        ),
                    isFavorite = true,
                    checkedIngredientIds = setOf("1"),
                    completedStepIndices = setOf(0),
                    baseServings = 2,
                    servings = 2,
                    pantry =
                        PantryState.Ready(
                            itemsById =
                                mapOf(
                                    "1" to
                                        IngredientAvailabilityItem(
                                            recipeIngredientId = "1",
                                            ingredientId = "food-1",
                                            availability = IngredientAvailability.AVAILABLE,
                                        ),
                                    "2" to
                                        IngredientAvailabilityItem(
                                            recipeIngredientId = "2",
                                            ingredientId = "food-2",
                                            availability = IngredientAvailability.INSUFFICIENT,
                                            requiredQtyBase = 20.0,
                                            availableQtyBase = 10.0,
                                            missingQtyBase = 10.0,
                                            baseUnit = "g",
                                        ),
                                    "3" to
                                        IngredientAvailabilityItem(
                                            recipeIngredientId = "3",
                                            ingredientId = "food-3",
                                            availability = IngredientAvailability.MISSING,
                                        ),
                                ),
                        ),
                ),
            onBack = {},
            onRetry = {},
            onToggleFavorite = {},
            onToggleIngredient = {},
            onToggleStep = {},
            onServingsChange = {},
            onSelectTab = {},
            onRetryPantry = {},
        )
    }
}
