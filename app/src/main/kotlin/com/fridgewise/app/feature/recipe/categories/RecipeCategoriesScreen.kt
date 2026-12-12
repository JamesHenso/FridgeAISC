package com.fridgewise.app.feature.recipe.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.ui.components.FridgeWiseCard
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseErrorState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState

@Composable
fun RecipeCategoriesRoute(
    onOpenCategory: (RecipeCategory) -> Unit,
    onSignInAgain: () -> Unit,
    viewModel: RecipeCategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RecipeCategoriesScreen(
        state = state,
        onOpenCategory = onOpenCategory,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onSignInAgain = onSignInAgain,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeCategoriesScreen(
    state: RecipeCategoriesUiState,
    onOpenCategory: (RecipeCategory) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onSignInAgain: () -> Unit,
) {
    when (state) {
        RecipeCategoriesUiState.Loading -> {
            FridgeWiseLoadingState()
        }

        RecipeCategoriesUiState.Empty -> {
            FridgeWiseEmptyState(title = "Chưa có công thức nào", message = "Danh mục sẽ xuất hiện khi có công thức.")
        }

        is RecipeCategoriesUiState.Error -> {
            if (state.requiresSignIn) {
                FridgeWiseEmptyState(
                    title = "Cần đăng nhập lại",
                    message = state.message,
                    actionLabel = "Đăng nhập lại",
                    onAction = onSignInAgain,
                )
            } else {
                FridgeWiseErrorState(message = state.message, onRetry = onRetry)
            }
        }

        is RecipeCategoriesUiState.Content -> {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    modifier = Modifier.fillMaxSize().testTag("recipeCategoriesGrid"),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                        Text(
                            "Danh mục món ăn",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    items(state.categories, key = RecipeCategory::name, contentType = { "category" }) { category ->
                        CategoryCard(category = category, onClick = { onOpenCategory(category) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: RecipeCategory,
    onClick: () -> Unit,
) {
    val countLabel = "${category.recipeCount} món"
    FridgeWiseCard(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("category_${category.name}")
                .semantics(mergeDescendants = true) { contentDescription = "${category.name}, $countLabel" },
    ) {
        Column {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(MaterialTheme.shapes.medium)
                        // E5: shown as a neutral placeholder when the image is missing or fails.
                        .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                if (category.coverImageUrl != null) {
                    AsyncImage(
                        model = category.coverImageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(Modifier.padding(12.dp)) {
                Text(
                    category.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Entry row shown above the Recipes tab home (contract §9.2: placement still to be confirmed). */
@Composable
fun CategoriesEntry(onClick: () -> Unit) {
    FridgeWiseCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("openCategories"),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                "Xem theo danh mục",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Thịt, cá, hải sản, rau củ…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
