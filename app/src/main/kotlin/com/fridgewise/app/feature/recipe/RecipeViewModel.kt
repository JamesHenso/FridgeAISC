package com.fridgewise.app.feature.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipeCategoriesUseCase
import com.fridgewise.app.feature.recipe.domain.usecase.SearchRecipesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RecipeViewModel
    @Inject
    constructor(
        private val searchRecipes: SearchRecipesUseCase,
        private val getRecipeCategories: GetRecipeCategoriesUseCase,
    ) : ViewModel() {
        internal constructor(
            searchRecipes: SearchRecipesUseCase,
        ) : this(
            searchRecipes = searchRecipes,
            getRecipeCategories = GetRecipeCategoriesUseCase(EmptyRecipeCatalogRepository),
        )

        private val _uiState = MutableStateFlow<RecipeUiState>(RecipeUiState.Initial)
        val uiState: StateFlow<RecipeUiState> = _uiState.asStateFlow()

        private val _query = MutableStateFlow("")
        val query: StateFlow<String> = _query.asStateFlow()

        private val _selectedMethod = MutableStateFlow(RecipeCookingMethods.ALL)
        val selectedMethod: StateFlow<String> = _selectedMethod.asStateFlow()

        private val _categories = MutableStateFlow<List<RecipeCategory>>(emptyList())
        val categories: StateFlow<List<RecipeCategory>> = _categories.asStateFlow()

        private val _isCategoriesLoading = MutableStateFlow(false)
        val isCategoriesLoading: StateFlow<Boolean> = _isCategoriesLoading.asStateFlow()

        private val _selectedCategory = MutableStateFlow<String?>(null)
        val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

        private val _totalCount = MutableStateFlow(0)
        val totalCount: StateFlow<Int> = _totalCount.asStateFlow()

        private var categoriesJob: Job? = null
        private var searchJob: Job? = null
        private var loadMoreJob: Job? = null
        private var generation = 0L
        private var currentPage = 1
        private var hasMore = false
        private var isLoadingMore = false
        private var visibleRecipes = emptyList<Recipe>()
        private var failedPage: Int? = null
        private var activeSessionId: String? = null
        private var hasColdStartLoad = true

        init {
            loadCategories()
            startSearch()
        }

        fun onSessionChanged(sessionId: String) {
            if (activeSessionId == sessionId) return
            if (activeSessionId == null && hasColdStartLoad) {
                activeSessionId = sessionId
                hasColdStartLoad = false
                return
            }
            hasColdStartLoad = false
            activeSessionId = sessionId
            _query.value = ""
            _selectedMethod.value = RecipeCookingMethods.ALL
            _selectedCategory.value = null
            _totalCount.value = 0
            visibleRecipes = emptyList()
            hasMore = false
            loadCategories()
            startSearch()
        }

        fun onSessionEnded(sessionId: String) {
            if (activeSessionId != sessionId) return
            activeSessionId = null
            hasColdStartLoad = false
            generation++
            categoriesJob?.cancel()
            searchJob?.cancel()
            loadMoreJob?.cancel()
            currentPage = 1
            hasMore = false
            isLoadingMore = false
            failedPage = null
            visibleRecipes = emptyList()
            _query.value = ""
            _selectedMethod.value = RecipeCookingMethods.ALL
            _selectedCategory.value = null
            _categories.value = emptyList()
            _isCategoriesLoading.value = false
            _totalCount.value = 0
            _uiState.value = RecipeUiState.Initial
        }

        fun onQueryChange(value: String) {
            val limited = value.take(SearchRecipesUseCase.MAX_QUERY_LENGTH)
            if (_query.value == limited) return
            _query.value = limited
            startSearch(debounce = true)
        }

        fun submitSearch() {
            startSearch(debounce = false)
        }

        fun onMethodSelected(method: String) {
            if (_selectedMethod.value == method) return
            _selectedMethod.value = method
            startSearch(debounce = false)
        }

        fun onCategorySelected(category: String?) {
            val normalized = category?.trim()?.takeIf { it.isNotEmpty() }
            if (_selectedCategory.value == normalized) return
            _selectedCategory.value = normalized
            startSearch(debounce = false)
        }

        fun clearFilters() {
            _query.value = ""
            _selectedCategory.value = null
            _selectedMethod.value = RecipeCookingMethods.ALL
            startSearch(debounce = false)
        }

        fun retry() {
            if (_categories.value.isEmpty() && categoriesJob?.isActive != true) {
                loadCategories()
            }
            startSearch(debounce = false)
        }

        fun retryLoadMore() {
            val page = failedPage ?: (currentPage + 1)
            loadMore(page, isRetry = true)
        }

        fun loadMore() {
            loadMore(currentPage + 1)
        }

        private fun loadCategories() {
            categoriesJob?.cancel()
            categoriesJob =
                viewModelScope.launch {
                    _isCategoriesLoading.value = true
                    try {
                        _categories.value = getRecipeCategories()
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        // Category bar falls back gracefully to "Tất cả" when facets fail.
                    } finally {
                        _isCategoriesLoading.value = false
                    }
                }
        }

        private fun loadMore(
            nextPage: Int,
            isRetry: Boolean = false,
        ) {
            if (!hasMore || isLoadingMore || searchJob?.isActive == true) return
            if (!isRetry && _uiState.value is RecipeUiState.PaginationError) return
            isLoadingMore = true
            failedPage = null
            val requestGeneration = generation
            val requestQuery = _query.value
            val requestMethod = _selectedMethod.value
            val requestCategory = _selectedCategory.value
            loadMoreJob =
                viewModelScope.launch {
                    _uiState.value = RecipeUiState.LoadingMore(visibleRecipes, hasMore)
                    try {
                        val page =
                            searchRecipes(
                                query = requestQuery,
                                cookingMethod = requestMethod,
                                page = nextPage,
                                limit = PAGE_SIZE,
                                category = requestCategory,
                            )
                        if (requestGeneration != generation) return@launch
                        val unique =
                            (visibleRecipes + page.data)
                                .distinctBy { it.id }
                        visibleRecipes = unique
                        currentPage = page.page
                        hasMore = page.page < page.totalPages
                        _totalCount.value = page.total
                        _uiState.value = RecipeUiState.Content(unique, hasMore)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        if (requestGeneration == generation) {
                            if (showSignInError(exception)) return@launch
                            _uiState.value =
                                RecipeUiState.PaginationError(
                                    recipes = visibleRecipes,
                                    hasMore = true,
                                    message = searchErrorMessage(exception, R.string.recipe_load_more_error),
                                )
                            failedPage = nextPage
                        }
                    } finally {
                        if (requestGeneration == generation) isLoadingMore = false
                    }
                }
        }

        private fun startSearch(debounce: Boolean = false) {
            searchJob?.cancel()
            loadMoreJob?.cancel()
            val requestGeneration = ++generation
            val requestQuery = _query.value
            val requestMethod = _selectedMethod.value
            val requestCategory = _selectedCategory.value
            currentPage = 1
            hasMore = false
            isLoadingMore = false
            failedPage = null
            searchJob =
                viewModelScope.launch {
                    if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)
                    _uiState.value = RecipeUiState.Loading
                    try {
                        val page =
                            searchRecipes(
                                query = requestQuery,
                                cookingMethod = requestMethod,
                                page = 1,
                                limit = PAGE_SIZE,
                                category = requestCategory,
                            )
                        if (requestGeneration != generation) return@launch
                        val unique = page.data.distinctBy { it.id }
                        visibleRecipes = unique
                        currentPage = page.page
                        hasMore = page.page < page.totalPages
                        _totalCount.value = if (unique.isEmpty()) 0 else page.total
                        _uiState.value =
                            if (unique.isEmpty()) {
                                RecipeUiState.Empty(requestQuery)
                            } else {
                                RecipeUiState.Content(unique, hasMore)
                            }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        if (requestGeneration == generation) {
                            if (showSignInError(exception)) return@launch
                            _totalCount.value = 0
                            _uiState.value =
                                RecipeUiState.Error(searchErrorMessage(exception, R.string.recipe_load_error))
                        }
                    }
                }
        }

        private fun showSignInError(exception: Exception): Boolean {
            if ((exception as? RecipeCatalogException)?.error != RecipeCatalogError.Unauthorized) return false

            visibleRecipes = emptyList()
            hasMore = false
            _totalCount.value = 0
            _uiState.value =
                RecipeUiState.Error(
                    message = UiText.Resource(R.string.recipe_search_access_error),
                    requiresSignIn = true,
                )
            return true
        }

        private fun searchErrorMessage(
            exception: Exception,
            fallback: Int,
        ): UiText.Resource =
            UiText.Resource(
                when ((exception as? RecipeCatalogException)?.error) {
                    RecipeCatalogError.Network -> R.string.recipe_search_network_error
                    else -> fallback
                },
            )

        private object EmptyRecipeCatalogRepository : RecipeCatalogRepository {
            override suspend fun getCatalogFacets(): List<RecipeFacet> = emptyList()

            override suspend fun getRecipesByCategory(
                category: String,
                method: String?,
                offset: Long,
                limit: Int,
            ): RecipePage = RecipePage(emptyList(), 1, limit, 0, 1)
        }

        companion object {
            const val PAGE_SIZE = 10
            const val SEARCH_DEBOUNCE_MILLIS = 400L
        }
    }
