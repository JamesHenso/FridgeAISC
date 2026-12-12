package com.fridgewise.app.feature.recipe.categories

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.feature.recipe.domain.model.MethodCount
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipesByCategoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable data object RecipeCategoriesDestination

/**
 * Typed destination for the per-category list (contract §6.3). Navigation URL-encodes the values (E6).
 * Method chips (D5) travel with the route so they render without another catalog request.
 */
@Serializable
data class CategoryRecipesDestination(
    val category: String,
    val methodCounts: String = "",
) {
    companion object {
        const val ARG_CATEGORY = "category"
        const val ARG_METHOD_COUNTS = "methodCounts"
        private const val ITEM_SEPARATOR = '|'
        private const val FIELD_SEPARATOR = '~'

        fun encodeMethods(methods: List<MethodCount>): String =
            methods.joinToString(ITEM_SEPARATOR.toString()) { "${it.method}$FIELD_SEPARATOR${it.recipeCount}" }

        fun decodeMethods(encoded: String?): List<MethodCount> =
            encoded
                .orEmpty()
                .split(ITEM_SEPARATOR)
                .mapNotNull { item ->
                    val parts = item.split(FIELD_SEPARATOR)
                    val count = parts.getOrNull(1)?.toIntOrNull()
                    if (parts.size == 2 && parts[0].isNotBlank() &&
                        count != null
                    ) {
                        MethodCount(parts[0], count)
                    } else {
                        null
                    }
                }
    }
}

data class CategoryRecipesUiState(
    val category: String,
    val methods: List<MethodCount> = emptyList(),
    /** null = "Tất cả". */
    val selectedMethod: String? = null,
    val recipes: List<Recipe> = emptyList(),
    val total: Int = 0,
    val status: ListStatus = ListStatus.Loading,
) {
    val canLoadMore: Boolean get() = status == ListStatus.Idle && recipes.size < total
}

sealed interface ListStatus {
    data object Loading : ListStatus

    data object Idle : ListStatus

    data object LoadingMore : ListStatus

    /** E8: the selected chip has no recipes. */
    data object Empty : ListStatus

    data class Error(
        val message: String,
        val requiresSignIn: Boolean = false,
    ) : ListStatus

    /** E4: page > 1 failed; keep what is already shown. */
    data class LoadMoreError(
        val message: String,
    ) : ListStatus
}

@HiltViewModel
class CategoryRecipesViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val getRecipesByCategory: GetRecipesByCategoryUseCase,
    ) : ViewModel() {
        private val category: String =
            requireNotNull(savedStateHandle.get<String>(CategoryRecipesDestination.ARG_CATEGORY)) { "Missing category" }
        private val _uiState =
            MutableStateFlow(
                CategoryRecipesUiState(
                    category = category,
                    methods =
                        CategoryRecipesDestination.decodeMethods(
                            savedStateHandle.get<String>(CategoryRecipesDestination.ARG_METHOD_COUNTS),
                        ),
                ),
            )
        val uiState: StateFlow<CategoryRecipesUiState> = _uiState.asStateFlow()

        /** E9: only the latest filter's response may update the list. */
        private var loadJob: Job? = null

        init {
            loadFirstPage()
        }

        fun onMethodSelected(method: String?) {
            if (method == _uiState.value.selectedMethod) return
            _uiState.update { it.copy(selectedMethod = method) }
            loadFirstPage()
        }

        fun clearFilter() = onMethodSelected(null)

        fun retry() = loadFirstPage()

        fun loadMore() {
            if (!_uiState.value.canLoadMore) return
            loadNextPage()
        }

        fun retryLoadMore() {
            if (_uiState.value.status !is ListStatus.LoadMoreError) return
            loadNextPage()
        }

        private fun loadFirstPage() {
            loadJob?.cancel()
            _uiState.update { it.copy(recipes = emptyList(), total = 0, status = ListStatus.Loading) }
            val method = _uiState.value.selectedMethod
            loadJob =
                viewModelScope.launch {
                    try {
                        val page = getRecipesByCategory(category, method, offset = 0)
                        _uiState.update {
                            it.copy(
                                recipes = page.data,
                                total = page.total,
                                status = if (page.data.isEmpty()) ListStatus.Empty else ListStatus.Idle,
                            )
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        val signIn = exception.isUnauthorized()
                        _uiState.update {
                            it.copy(status = ListStatus.Error(if (signIn) SESSION_EXPIRED else LOAD_FAILED, signIn))
                        }
                    }
                }
        }

        private fun loadNextPage() {
            val current = _uiState.value
            _uiState.update { it.copy(status = ListStatus.LoadingMore) }
            loadJob =
                viewModelScope.launch {
                    try {
                        val page =
                            getRecipesByCategory(
                                category,
                                current.selectedMethod,
                                offset = current.recipes.size.toLong(),
                            )
                        _uiState.update { state ->
                            val merged = (state.recipes + page.data).distinctBy(Recipe::id)
                            state.copy(recipes = merged, total = page.total, status = ListStatus.Idle)
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        _uiState.update { it.copy(status = ListStatus.LoadMoreError(LOAD_MORE_FAILED)) }
                    }
                }
        }

        private fun Exception.isUnauthorized() =
            (this as? RecipeCatalogException)?.error == RecipeCatalogError.Unauthorized

        companion object {
            const val LOAD_FAILED = "Không tải được danh sách món. Thử lại."
            const val LOAD_MORE_FAILED = "Tải thêm thất bại."
            const val SESSION_EXPIRED = "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
        }
    }
