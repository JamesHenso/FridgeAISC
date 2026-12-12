package com.fridgewise.app.feature.recipe.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewise.app.R
import com.fridgewise.app.feature.recipe.RecipeShowcaseCard
import com.fridgewise.app.feature.recipe.RecipeUiTokens
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.navigation.LocalMainBottomBarPadding
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseErrorState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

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
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = 16.dp + bottomBarPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        val title =
                            state.totalCount?.let { stringResource(R.string.favorites_title_count, it) }
                                ?: stringResource(R.string.nav_favorites)
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                    }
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
                    items(recipes, key = Recipe::id) { recipe ->
                        RecipeShowcaseCard(recipe, onClick = { onOpenRecipe(recipe.id) })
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
