package com.fridgewise.app.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.feature.ingredient.IngredientRepository
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.inventory.domain.NoAccessibleFridgesException
import com.fridgewise.app.feature.inventory.domain.matches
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
class InventoryViewModel
    @Inject
    constructor(
        private val repository: InventoryRepository,
        private val ingredientRepository: IngredientRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<InventoryUiState>(InventoryUiState.Loading)
        val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()
        private var queryJob: Job? = null
        private var refreshJob: Job? = null
        private var refreshGeneration = 0L

        fun refresh() {
            val generation = ++refreshGeneration
            refreshJob?.cancel()
            val old = _uiState.value as? InventoryUiState.Content
            _uiState.value = old?.copy(isRefreshing = true, errorMessage = null) ?: InventoryUiState.Loading
            refreshJob =
                viewModelScope.launch {
                    try {
                        val dashboard = repository.loadDashboard()
                        if (generation != refreshGeneration) return@launch
                        val current = _uiState.value as? InventoryUiState.Content
                        val categories = deriveInventoryCategories(dashboard.foods)
                        val preservedCategory =
                            current?.selectedCategory?.takeIf { selected ->
                                categories.any { it.name == selected }
                            }
                        updateContent(
                            InventoryUiState.Content(
                                dashboard = dashboard,
                                filter = current?.filter ?: InventoryFilter.STOCK_OK,
                                query = current?.query.orEmpty(),
                                selectedCategory = preservedCategory,
                                categories = categories,
                                ingredientSearchResults = current?.ingredientSearchResults.orEmpty(),
                                isSearchingIngredients = current?.isSearchingIngredients == true,
                                ingredientSearchError = current?.ingredientSearchError,
                            ),
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: NoAccessibleFridgesException) {
                        if (generation == refreshGeneration) _uiState.value = InventoryUiState.EmptyNoFridges
                    } catch (error: Exception) {
                        if (generation != refreshGeneration) return@launch
                        val current = _uiState.value as? InventoryUiState.Content
                        _uiState.value =
                            if (current != null && (error is FridgeError.Network || error is FridgeError.RateLimited)) {
                                current.copy(isRefreshing = false, errorMessage = error.message)
                            } else {
                                InventoryUiState.Error(
                                    message = error.message ?: "Không thể tải dữ liệu. Vui lòng thử lại.",
                                    requiresSignIn = error is FridgeError.Unauthorized,
                                )
                            }
                    }
                }
        }

        fun selectFilter(filter: InventoryFilter) {
            val current = _uiState.value as? InventoryUiState.Content ?: return
            updateContent(current.copy(filter = filter))
        }

        fun selectCategory(category: String?) {
            val current = _uiState.value as? InventoryUiState.Content ?: return
            val nextCategory = if (category == null || current.selectedCategory == category) null else category
            updateContent(current.copy(selectedCategory = nextCategory))
        }

        fun onQueryChange(query: String) {
            val current = _uiState.value as? InventoryUiState.Content ?: return
            val clean = query.take(MAX_QUERY_LENGTH)
            queryJob?.cancel()
            if (clean.isBlank()) {
                _uiState.value =
                    current.copy(
                        query = clean,
                        ingredientSearchResults = emptyList(),
                        isSearchingIngredients = false,
                        ingredientSearchError = null,
                    )
                return
            }
            _uiState.value =
                current.copy(
                    query = clean,
                    isSearchingIngredients = true,
                    ingredientSearchError = null,
                )
            queryJob =
                viewModelScope.launch {
                    delay(SEARCH_DEBOUNCE_MS)
                    try {
                        val page = ingredientRepository.search(clean, offset = 0)
                        val latest = _uiState.value as? InventoryUiState.Content ?: return@launch
                        if (latest.query != clean) return@launch
                        _uiState.value =
                            latest.copy(
                                ingredientSearchResults = page.items,
                                isSearchingIngredients = false,
                                ingredientSearchError = null,
                            )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: FoodError) {
                        val latest = _uiState.value as? InventoryUiState.Content ?: return@launch
                        if (latest.query != clean) return@launch
                        _uiState.value =
                            latest.copy(
                                isSearchingIngredients = false,
                                ingredientSearchError = error,
                            )
                    }
                }
        }

        private fun updateContent(content: InventoryUiState.Content) {
            val dashboard = content.dashboard
            val selectedCategory = content.selectedCategory
            val visible =
                dashboard.foods.filter { food ->
                    food.matches(content.filter, dashboard.summary.asOfDate, dashboard.summary.thresholdDays) &&
                        (selectedCategory == null || food.normalizedCategoryName() == selectedCategory)
                }
            _uiState.value = content.copy(filteredFoods = visible)
        }

        companion object {
            const val MAX_QUERY_LENGTH = 100
            const val SEARCH_DEBOUNCE_MS = 250L
        }
    }
