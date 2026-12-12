package com.fridgewise.app.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.feature.inventory.domain.InventoryFilter
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.inventory.domain.ManualFood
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
import java.text.Normalizer
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class InventoryViewModel
    @Inject
    constructor(
        private val repository: InventoryRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<InventoryUiState>(InventoryUiState.Loading)
        val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()
        private val mutableManualFood = MutableStateFlow<ManualFoodForm?>(null)
        internal val manualFood = mutableManualFood.asStateFlow()
        private var pendingAdd: PendingAdd? = null
        private var queryJob: Job? = null
        private var refreshJob: Job? = null
        private var refreshGeneration = 0L

        internal fun openManualFood() {
            val fridge = (_uiState.value as? InventoryUiState.Content)?.dashboard?.fridge ?: return
            if (fridge.canAddFood && mutableManualFood.value == null) mutableManualFood.value = ManualFoodForm(fridge)
        }

        internal fun closeManualFood() {
            if (mutableManualFood.value?.isSaving == true) return
            mutableManualFood.value = null
            pendingAdd = null
        }

        internal fun updateManualFood(
            field: ManualFoodField,
            value: String,
        ) {
            val form = mutableManualFood.value ?: return
            if (form.isSaving || form.requiresSignIn) return
            val edited = form.copy(saveError = null)
            mutableManualFood.value =
                when (field) {
                    ManualFoodField.NAME -> edited.copy(name = value)
                    ManualFoodField.QUANTITY -> edited.copy(quantity = value)
                    ManualFoodField.UNIT -> edited.copy(unit = value)
                    ManualFoodField.EXPIRY_DATE -> edited.copy(expiryDate = value)
                    ManualFoodField.PRICE -> edited.copy(price = value)
                }
        }

        internal fun saveManualFood() {
            val form = mutableManualFood.value ?: return
            if (form.isSaving || form.requiresSignIn) return
            val content = _uiState.value
            val fridge = (content as? InventoryUiState.Content)?.dashboard?.fridge
            if (fridge?.id != form.fridge.id || !fridge.canAddFood) {
                mutableManualFood.value =
                    form.copy(
                        saveError =
                            if (content is InventoryUiState.Error) {
                                content.message
                            } else {
                                "Tủ đang dùng đã thay đổi hoặc bạn không có quyền thêm thực phẩm."
                            },
                        requiresSignIn = content is InventoryUiState.Error && content.requiresSignIn,
                    )
                return
            }

            val payload = form.toPayload()
            if (payload == null) {
                mutableManualFood.value = form.copy(showErrors = true)
                return
            }
            val attempt = pendingAdd?.takeIf { it.food == payload } ?: PendingAdd(payload, UUID.randomUUID().toString())
            pendingAdd = attempt
            mutableManualFood.value = form.copy(isSaving = true, saveError = null)
            viewModelScope.launch {
                try {
                    repository.addManualFood(form.fridge.id, payload, attempt.key)
                    pendingAdd = null
                    mutableManualFood.value = null
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: FridgeError) {
                    mutableManualFood.value =
                        form.copy(saveError = error.message, requiresSignIn = error is FridgeError.Unauthorized)
                }
            }
        }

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
            _uiState.value = current.copy(query = clean)
            queryJob?.cancel()
            queryJob =
                viewModelScope.launch {
                    delay(SEARCH_DEBOUNCE_MS)
                    val latest = _uiState.value as? InventoryUiState.Content ?: return@launch
                    updateContent(latest)
                }
        }

        private fun updateContent(content: InventoryUiState.Content) {
            val dashboard = content.dashboard
            val normalized = normalize(content.query)
            val selectedCategory = content.selectedCategory
            val visible =
                dashboard.foods.filter { food ->
                    food.matches(content.filter, dashboard.summary.asOfDate, dashboard.summary.thresholdDays) &&
                        (selectedCategory == null || food.normalizedCategoryName() == selectedCategory) &&
                        (
                            normalized.isBlank() || normalize(food.name).contains(normalized) ||
                                normalize(food.rawName.orEmpty()).contains(normalized)
                        )
                }
            _uiState.value = content.copy(filteredFoods = visible)
        }

        private fun normalize(value: String): String =
            Normalizer
                .normalize(value.trim(), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .lowercase()
                .replace(Regex("\\s+"), " ")

        private data class PendingAdd(
            val food: ManualFood,
            val key: String,
        )

        companion object {
            const val MAX_QUERY_LENGTH = 100
            const val SEARCH_DEBOUNCE_MS = 250L
        }
    }
