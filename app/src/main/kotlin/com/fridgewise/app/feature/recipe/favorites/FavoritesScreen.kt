package com.fridgewise.app.feature.recipe.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.feature.inventory.InventoryUiTokens
import com.fridgewise.app.feature.recipe.EditorialMetadataPill
import com.fridgewise.app.feature.recipe.RecipeCategoryIcons
import com.fridgewise.app.feature.recipe.RecipeUiTokens
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.navigation.LocalMainBottomBarPadding
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseErrorState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState
import com.fridgewise.app.ui.theme.DisplayFontFamily
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal class FavoritesActions(
    val state: FavoritesState,
    val refresh: () -> Unit,
    val refreshStatus: () -> Unit,
    val ensurePage: () -> Unit,
    val loadMore: () -> Unit,
    val setFavorite: (Recipe, Boolean, (FavoriteError) -> Unit) -> Unit,
    val retryPage: () -> Unit = refresh,
)

internal val LocalFavorites = compositionLocalOf<FavoritesActions?> { null }
internal val LocalFavoriteSnackbar = compositionLocalOf<SnackbarHostState?> { null }

@Composable
internal fun FavoritesHost(
    viewModel: FavoritesViewModel,
    activeSessionId: String?,
    screenSessionId: String,
    onSignInAgain: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val matches = activeSessionId == screenSessionId && state.sessionId == screenSessionId
    val current = if (matches) state else FavoritesState()
    val isCurrent = { matches && viewModel.state.value.sessionId == screenSessionId }
    val actions =
        FavoritesActions(
            current,
            { if (isCurrent()) viewModel.refresh() },
            { if (isCurrent()) viewModel.refreshStatus() },
            { if (isCurrent()) viewModel.ensurePage() },
            { if (isCurrent()) viewModel.loadMore() },
            { recipe, liked, onError -> if (isCurrent()) viewModel.setFavorite(recipe, liked, onError) },
            { if (isCurrent()) viewModel.retryPage() },
        )
    CompositionLocalProvider(LocalFavorites provides actions, content = content)
    if (current.sessionExpired) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.favorites_session_expired)) },
            confirmButton = {
                TextButton(onClick = onSignInAgain) { Text(stringResource(R.string.favorites_sign_in)) }
            },
        )
    }
}

@Composable
internal fun favoriteMutationError(
    snackbar: SnackbarHostState? = LocalFavoriteSnackbar.current,
): (FavoriteError) -> Unit {
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    return { error ->
        if (snackbar != null && owner.lifecycle.currentState == Lifecycle.State.RESUMED) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val observer =
                    LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE) cancel()
                    }
                owner.lifecycle.addObserver(observer)
                try {
                    snackbar.showSnackbar(resources.getString(error.messageResource()))
                } finally {
                    owner.lifecycle.removeObserver(observer)
                }
            }
        }
    }
}

@Composable
internal fun FavoriteCardButton(
    recipe: Recipe,
    modifier: Modifier = Modifier,
) {
    val favorites = LocalFavorites.current ?: return
    val state = favorites.state
    val liked = state.contains(recipe.id)
    val pending = recipe.id in state.pendingRecipeIds
    val retry = liked == null && state.statusError != null && !state.isLoadingIds
    val onError = favoriteMutationError()
    val label = stringResource(favoriteButtonLabel(liked, pending, retry))
    IconButton(
        onClick = {
            if (liked != null) {
                favorites.setFavorite(recipe, !liked, onError)
            } else if (retry) {
                favorites.refreshStatus()
            }
        },
        enabled = !pending && (liked != null || retry),
        modifier =
            modifier
                .background(RecipeUiTokens.CardSurface, CircleShape)
                .semantics { contentDescription = label }
                .testTag("recipeFavorite_${recipe.id}"),
    ) {
        if (pending) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                painter =
                    painterResource(
                        if (liked == true) R.drawable.ic_recipe_heart_filled else R.drawable.ic_recipe_heart_outline,
                    ),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint =
                    when (liked) {
                        true -> RecipeUiTokens.FavoriteRed
                        false -> RecipeUiTokens.InkPrimary
                        null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    },
            )
        }
    }
}

internal fun favoriteButtonLabel(
    liked: Boolean?,
    pending: Boolean,
    retry: Boolean,
): Int =
    when {
        pending -> R.string.favorites_status_updating
        liked == true -> R.string.recipe_detail_favorite_remove
        liked == false -> R.string.recipe_detail_favorite_add
        retry -> R.string.favorites_status_retry
        else -> R.string.favorites_status_loading
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FavoritesScreen(onOpenRecipe: (String) -> Unit) {
    val favorites = LocalFavorites.current ?: return
    val state = favorites.state
    val recipes = state.recipes
    val error = state.pageError
    LaunchedEffect(state.sessionId) { favorites.ensurePage() }
    Box(
        modifier = Modifier.fillMaxSize().background(InventoryUiTokens.PageCanvas),
    ) {
        when {
            recipes == null && error != null -> {
                FridgeWiseErrorState(stringResource(error.messageResource()), favorites.retryPage)
            }

            recipes == null -> {
                FridgeWiseLoadingState()
            }

            else -> {
                val bottomBarPadding = LocalMainBottomBarPadding.current
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = favorites.refresh,
                    modifier = Modifier.fillMaxSize().testTag("favoritesRefresh"),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("favoritesList"),
                        contentPadding =
                            PaddingValues(
                                start = 14.dp,
                                top = 8.dp,
                                end = 14.dp,
                                bottom = 16.dp + bottomBarPadding,
                            ),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (error != null) {
                            item { FavoritesRetry(error, favorites.retryPage) }
                        }
                        if (recipes.isEmpty()) {
                            item {
                                Box(Modifier.fillParentMaxHeight(0.65f)) {
                                    FridgeWiseEmptyState(
                                        title = stringResource(R.string.favorites_empty_title),
                                        message = stringResource(R.string.favorites_empty_message),
                                    )
                                }
                            }
                        }
                        itemsIndexed(recipes, key = { _, recipe -> recipe.id }) { index, recipe ->
                            FavoriteHexRecipeRow(
                                recipe = recipe,
                                rotationDegrees = favoriteHexRotationDegrees(index, recipe.id),
                                onOpenRecipe = onOpenRecipe,
                            )
                        }
                        if (state.hasMore) {
                            item {
                                val loadMoreError = state.loadMoreError
                                when {
                                    state.isLoadingMore -> {
                                        CircularProgressIndicator(Modifier.size(24.dp))
                                    }

                                    loadMoreError != null -> {
                                        FavoritesRetry(loadMoreError, favorites.loadMore)
                                    }

                                    else -> {
                                        Button(onClick = favorites.loadMore, enabled = !state.isRefreshing) {
                                            Text(stringResource(R.string.favorites_load_more))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun favoriteHexRotationDegrees(
    index: Int,
    recipeId: String,
): Float = ((index * 19 + (recipeId.hashCode() and 0x7fffffff) % 7) % 60).toFloat()

internal class RoundedHexagonShape(
    private val rotationDegrees: Float,
    private val cornerRadius: Dp = 10.dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = minOf(size.width, size.height) / 2f
        val vertices =
            Array(6) { i ->
                val angleRad = Math.toRadians((rotationDegrees + i * 60f).toDouble())
                (cx + radius * cos(angleRad).toFloat()) to (cy + radius * sin(angleRad).toFloat())
            }
        val cornerPx = with(density) { cornerRadius.toPx() }
        val path = Path()
        for (i in 0 until 6) {
            val prev = vertices[(i + 5) % 6]
            val curr = vertices[i]
            val next = vertices[(i + 1) % 6]
            val dPrev = hypot(curr.first - prev.first, curr.second - prev.second)
            val dNext = hypot(next.first - curr.first, next.second - curr.second)
            val r = cornerPx.coerceAtMost(minOf(dPrev, dNext) * 0.45f)
            val startX = curr.first + (prev.first - curr.first) / dPrev * r
            val startY = curr.second + (prev.second - curr.second) / dPrev * r
            val endX = curr.first + (next.first - curr.first) / dNext * r
            val endY = curr.second + (next.second - curr.second) / dNext * r
            if (i == 0) {
                path.moveTo(startX, startY)
            } else {
                path.lineTo(startX, startY)
            }
            path.quadraticTo(curr.first, curr.second, endX, endY)
        }
        path.close()
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavoriteHexRecipeRow(
    recipe: Recipe,
    rotationDegrees: Float,
    onOpenRecipe: (String) -> Unit,
) {
    val hexShape = remember(rotationDegrees) { RoundedHexagonShape(rotationDegrees) }
    val fallbackPainter = painterResource(RecipeCategoryIcons.iconForRecipeFallback(recipe.category))
    val hasMetadata =
        recipe.servings > 0 || recipe.cookingTimeMinutes > 0 || !recipe.difficulty.isNullOrBlank()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(104.dp)
                    .shadow(4.dp, hexShape)
                    .border(1.5.dp, Color.White, hexShape)
                    .clip(hexShape)
                    .clickable(onClick = { onOpenRecipe(recipe.id) })
                    .semantics { contentDescription = recipe.name }
                    .testTag("favoriteHex_${recipe.id}"),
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
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
            if (hasMetadata) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (recipe.servings > 0) {
                        EditorialMetadataPill(
                            backgroundColor = RecipeUiTokens.PillServingsBg,
                            iconRes = R.drawable.ic_recipe_servings,
                            label = stringResource(R.string.recipe_servings_count, recipe.servings),
                            compact = true,
                        )
                    }
                    if (recipe.cookingTimeMinutes > 0) {
                        EditorialMetadataPill(
                            backgroundColor = RecipeUiTokens.PillTimeBg,
                            iconRes = R.drawable.ic_recipe_clock,
                            label = stringResource(R.string.recipe_minutes, recipe.cookingTimeMinutes),
                            compact = true,
                        )
                    }
                    if (!recipe.difficulty.isNullOrBlank()) {
                        EditorialMetadataPill(
                            backgroundColor = RecipeUiTokens.PillDifficultyBg,
                            iconRes = R.drawable.ic_recipe_difficulty,
                            label = recipe.difficulty,
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesRetry(
    error: FavoriteError,
    retry: () -> Unit,
) {
    Text(stringResource(error.messageResource()), color = MaterialTheme.colorScheme.error)
    TextButton(onClick = retry) { Text(stringResource(R.string.state_retry)) }
}

private fun FavoriteError.messageResource(): Int =
    when (this) {
        FavoriteError.Unauthenticated -> R.string.favorites_session_expired
        FavoriteError.Forbidden -> R.string.favorites_forbidden
        FavoriteError.Validation -> R.string.favorites_invalid_recipe
        FavoriteError.RecipeNotFound -> R.string.favorites_missing_recipe
        FavoriteError.Network -> R.string.recipe_search_network_error
        FavoriteError.Data, FavoriteError.Service -> R.string.recipe_favorite_error
    }
