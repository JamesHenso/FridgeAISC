package com.fridgewise.app.feature.ingredient

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.fridgewise.app.R
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.ui.components.FridgeWiseEmptyState
import com.fridgewise.app.ui.components.FridgeWiseLoadingState

@Composable
fun IngredientCatalogRoute(
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onSignInAgain: () -> Unit,
    viewModel: IngredientCatalogViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    IngredientCatalogScreen(
        query = query,
        results = results,
        onSearch = viewModel::search,
        onOpen = onOpen,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        onMore = viewModel::loadMore,
        onSignInAgain = onSignInAgain,
    )
}

@Composable
internal fun IngredientCatalogScreen(
    query: String,
    results: CatalogListState<CatalogIngredient>,
    onSearch: (String) -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onMore: () -> Unit,
    onSignInAgain: () -> Unit,
) {
    CatalogScaffold("Danh mục nguyên liệu", onBack) {
        OutlinedTextField(
            value = query,
            onValueChange = onSearch,
            label = { Text("Tìm tên hoặc tên gọi khác") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            trailingIcon = {
                if (query.isNotEmpty()) TextButton(onClick = { onSearch("") }) { Text("Xóa") }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onRefresh, enabled = !results.loading) { Text("Làm mới") }
        CatalogList(
            state = results,
            emptyTitle = "Không tìm thấy nguyên liệu",
            emptyMessage = "Thử một tên hoặc từ khóa khác.",
            onRetry = onRetry,
            onMore = onMore,
            onSignInAgain = onSignInAgain,
            key = CatalogIngredient::id,
        ) { ingredient ->
            CatalogCard(
                ingredient.name,
                ingredient.imageUrl,
                "${ingredient.category} · ${unitLabel(ingredient.baseUnit)}",
                fallbackRes = ingredient.localArtwork(),
            ) { onOpen(ingredient.id) }
        }
    }
}

@Composable
fun IngredientDetailRoute(
    onBack: () -> Unit,
    onAction: (IngredientAction) -> Unit,
    onRecipe: (String) -> Unit,
    onSaved: () -> Unit,
    onSignInAgain: () -> Unit,
    viewModel: IngredientDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection = state.selection
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    val title =
        when (viewModel.action) {
            IngredientAction.DETAIL -> "Chi tiết nguyên liệu"
            IngredientAction.ADD -> "Thêm vào tủ lạnh"
            IngredientAction.RECIPES -> "Công thức liên quan"
        }
    CatalogScaffold(title, onBack, allowBack = !state.saving) {
        when {
            state.loading -> {
                FridgeWiseLoadingState()
            }

            state.error != null -> {
                CatalogFailure(state.error ?: return@CatalogScaffold, viewModel::reload, onSignInAgain)
            }

            selection != null -> {
                when (viewModel.action) {
                    IngredientAction.DETAIL -> {
                        IngredientDetails(selection, onAction)
                    }

                    IngredientAction.ADD -> {
                        AddIngredientForm(state, selection, viewModel, onSignInAgain)
                    }

                    IngredientAction.RECIPES -> {
                        Text("Món với ${selection.ingredient.name}", style = MaterialTheme.typography.titleLarge)
                        CatalogList(
                            state = state.recipes,
                            emptyTitle = "Chưa có công thức liên quan",
                            emptyMessage = "Danh mục chưa có món dùng nguyên liệu này.",
                            onRetry = viewModel::loadRecipes,
                            onMore = viewModel::loadRecipes,
                            onSignInAgain = onSignInAgain,
                            key = RelatedRecipe::id,
                        ) { recipe ->
                            CatalogCard(recipe.name, recipe.imageUrl) { onRecipe(recipe.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun IngredientDetails(
    selection: IngredientSelection,
    onAction: (IngredientAction) -> Unit,
) {
    val ingredient = selection.ingredient
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CatalogImage(ingredient.imageUrl, Modifier.size(72.dp), ingredient.localArtwork())
            Column {
                Text(ingredient.name, style = MaterialTheme.typography.headlineSmall)
                Text(ingredient.category, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("Đơn vị gợi ý", style = MaterialTheme.typography.titleMedium)
        Text(selection.units.joinToString(" · ", transform = ::unitLabel))
        Button(onClick = { onAction(IngredientAction.ADD) }, modifier = Modifier.fillMaxWidth()) {
            Text("Thêm vào tủ lạnh")
        }
        OutlinedButton(onClick = { onAction(IngredientAction.RECIPES) }, modifier = Modifier.fillMaxWidth()) {
            Text("Xem công thức liên quan")
        }
    }
}

@Composable
private fun AddIngredientForm(
    state: IngredientDetailState,
    selection: IngredientSelection,
    viewModel: IngredientDetailViewModel,
    onSignInAgain: () -> Unit,
) {
    val quantity by viewModel.quantity.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val selectedUnit = unit.takeIf { it in selection.units } ?: selection.ingredient.baseUnit
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(selection.ingredient.name, style = MaterialTheme.typography.headlineSmall)
        state.fridge?.let { Text("Thêm vào ${it.name}") }
        OutlinedTextField(
            value = quantity,
            onValueChange = viewModel::changeQuantity,
            label = { Text("Số lượng") },
            isError = state.saveError is FoodError.Validation,
            enabled = !state.saving,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Đơn vị")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            selection.units.forEach {
                FilterChip(
                    selected = it == selectedUnit,
                    onClick = { viewModel.selectUnit(it) },
                    label = { Text(unitLabel(it)) },
                    enabled = !state.saving,
                )
            }
        }
        state.saveError?.let {
            Text(it.message, color = MaterialTheme.colorScheme.error)
            if (it is FoodError.Unauthorized) TextButton(onClick = onSignInAgain) { Text("Đăng nhập lại") }
        }
        Button(
            onClick = viewModel::save,
            enabled = !state.saving && !state.saved && state.saveError !is FoodError.Unauthorized,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    state.saving -> "Đang lưu…"
                    state.saveError is FoodError.Network -> "Thử lưu lại"
                    else -> "Lưu thực phẩm"
                },
            )
        }
    }
}

@Composable
private fun <T> CatalogList(
    state: CatalogListState<T>,
    emptyTitle: String,
    emptyMessage: String,
    onRetry: () -> Unit,
    onMore: () -> Unit,
    onSignInAgain: () -> Unit,
    key: (T) -> String,
    content: @Composable (T) -> Unit,
) {
    if (state.items.isEmpty()) {
        when {
            state.loading -> FridgeWiseLoadingState()
            state.error != null -> CatalogFailure(state.error, onRetry, onSignInAgain)
            else -> FridgeWiseEmptyState(emptyTitle, emptyMessage)
        }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.items, key = key) { content(it) }
        item {
            when {
                state.loading -> {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp))
                }

                state.error != null -> {
                    CatalogFailure(state.error, onRetry, onSignInAgain)
                }

                state.hasMore -> {
                    OutlinedButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) {
                        Text("Tải thêm")
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogFailure(
    error: FoodError,
    onRetry: () -> Unit,
    onSignInAgain: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(error.message, color = MaterialTheme.colorScheme.error)
        if (error is FoodError.Unauthorized) {
            OutlinedButton(onClick = onSignInAgain) { Text("Đăng nhập lại") }
        } else {
            OutlinedButton(onClick = onRetry) { Text("Thử lại") }
        }
    }
}

@Composable
private fun CatalogCard(
    name: String,
    imageUrl: String?,
    subtitle: String? = null,
    fallbackRes: Int = R.drawable.ic_recipe_ingredients,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CatalogImage(imageUrl, Modifier.size(54.dp), fallbackRes)
            Column {
                Text(name, style = MaterialTheme.typography.titleMedium)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun CatalogImage(
    url: String?,
    modifier: Modifier = Modifier,
    @androidx.annotation.DrawableRes fallbackRes: Int = R.drawable.ic_recipe_ingredients,
) {
    val fallback = painterResource(fallbackRes)
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = fallback,
            fallback = fallback,
            error = fallback,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogScaffold(
    title: String,
    onBack: () -> Unit,
    allowBack: Boolean = true,
    content: @Composable () -> Unit,
) {
    androidx.activity.compose.BackHandler(enabled = !allowBack) {}
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = allowBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

private fun unitLabel(unit: String): String =
    when (unit) {
        "pcs" -> "cái"
        "M" -> "M (muỗng canh)"
        "m" -> "m (muỗng cà phê)"
        else -> unit
    }
