package com.fridgewise.app.feature.recipe.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.ui.components.FridgeWiseCard
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseErrorState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState

@Composable
fun CategoryRecipesRoute(
    onSignInAgain: () -> Unit,
    onOpenRecipe: (String) -> Unit = {},
    viewModel: CategoryRecipesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CategoryRecipesScreen(
        state = state,
        onMethodSelected = viewModel::onMethodSelected,
        onClearFilter = viewModel::clearFilter,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onRetryLoadMore = viewModel::retryLoadMore,
        onSignInAgain = onSignInAgain,
        onRecipeClick = onOpenRecipe,
    )
}

@Composable
fun CategoryRecipesScreen(
    state: CategoryRecipesUiState,
    onMethodSelected: (String?) -> Unit,
    onClearFilter: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onSignInAgain: () -> Unit,
    onRecipeClick: (String) -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Text(
                state.category,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.testTag("categoryTitle"),
            )
            if (state.total > 0) {
                Text(
                    "${state.total} món",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MethodChips(state = state, onMethodSelected = onMethodSelected)

        Box(Modifier.weight(1f)) {
            when (val status = state.status) {
                ListStatus.Loading -> {
                    FridgeWiseLoadingState()
                }

                ListStatus.Empty -> {
                    FridgeWiseEmptyState(
                        title = "Không có món phù hợp",
                        message = "Thử bỏ bộ lọc cách nấu.",
                        actionLabel = "Bỏ lọc",
                        onAction = onClearFilter,
                    )
                }

                is ListStatus.Error -> {
                    if (status.requiresSignIn) {
                        FridgeWiseEmptyState(
                            "Cần đăng nhập lại",
                            status.message,
                            actionLabel = "Đăng nhập lại",
                            onAction = onSignInAgain,
                        )
                    } else {
                        FridgeWiseErrorState(message = status.message, onRetry = onRetry)
                    }
                }

                ListStatus.Idle, ListStatus.LoadingMore, is ListStatus.LoadMoreError -> {
                    RecipeList(
                        state = state,
                        onLoadMore = onLoadMore,
                        onRetryLoadMore = onRetryLoadMore,
                        onRecipeClick = onRecipeClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun MethodChips(
    state: CategoryRecipesUiState,
    onMethodSelected: (String?) -> Unit,
) {
    if (state.methods.isEmpty()) return
    LazyRow(
        modifier = Modifier.fillMaxWidth().testTag("methodChips"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            MethodChip(label = "Tất cả", selected = state.selectedMethod == null) { onMethodSelected(null) }
        }
        items(state.methods, key = { it.method }) { method ->
            MethodChip(
                label = "${method.method} · ${method.recipeCount}",
                selected = state.selectedMethod == method.method,
            ) { onMethodSelected(method.method) }
        }
    }
}

@Composable
private fun MethodChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = MaterialTheme.shapes.extraLarge,
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
    )
}

@Composable
private fun RecipeList(
    state: CategoryRecipesUiState,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onRecipeClick: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val last =
                listState.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd, state.canLoadMore) {
        if (nearEnd && state.canLoadMore) onLoadMore()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("categoryRecipeList"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.recipes, key = Recipe::id, contentType = { "recipe" }) { recipe ->
            RecipeRow(recipe = recipe, onClick = { onRecipeClick(recipe.id) })
        }
        when (val status = state.status) {
            ListStatus.LoadingMore -> {
                item(key = "loading-more", contentType = "footer") {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }

            is ListStatus.LoadMoreError -> {
                item(key = "load-more-error", contentType = "footer") {
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("loadMoreError"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(status.message, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetryLoadMore) { Text("Thử lại") }
                    }
                }
            }

            else -> {
                Unit
            }
        }
    }
}

@Composable
private fun RecipeRow(
    recipe: Recipe,
    onClick: () -> Unit,
) {
    FridgeWiseCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                recipe.imageUrl?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    recipe.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    recipe.cookingMethod,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                val meta =
                    listOfNotNull(
                        recipe.cookingTimeMinutes.takeIf { it > 0 }?.let { "$it phút" },
                        recipe.difficulty,
                    ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val LOAD_MORE_THRESHOLD = 3
