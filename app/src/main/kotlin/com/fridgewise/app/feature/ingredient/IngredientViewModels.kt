package com.fridgewise.app.feature.ingredient

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.inventory.domain.FoodError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject

data class CatalogListState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = true,
    val hasMore: Boolean = false,
    val error: FoodError? = null,
)

@HiltViewModel
class IngredientCatalogViewModel
    @Inject
    constructor(
        private val repository: IngredientRepository,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        val query = savedState.getStateFlow("query", "")
        private val _results = MutableStateFlow(CatalogListState<CatalogIngredient>())
        val results = _results.asStateFlow()
        private var request: Job? = null

        init {
            load()
        }

        fun search(value: String) {
            val clean = value.take(100)
            if (clean == query.value) return
            savedState["query"] = clean
            load(debounce = true)
        }

        fun refresh() = load()

        fun retry() = load(append = _results.value.items.isNotEmpty())

        fun loadMore() {
            if (!_results.value.loading && _results.value.hasMore) load(append = true)
        }

        private fun load(
            append: Boolean = false,
            debounce: Boolean = false,
        ) {
            request?.cancel()
            val text = query.value
            val previous = if (append) _results.value.items else emptyList()
            _results.value = CatalogListState(items = previous)
            request =
                viewModelScope.launch {
                    if (debounce) delay(250)
                    try {
                        val page = repository.search(text, previous.size)
                        ensureActive()
                        _results.value =
                            CatalogListState(
                                items = previous + page.items,
                                loading = false,
                                hasMore = page.hasMore,
                            )
                    } catch (error: FoodError) {
                        ensureActive()
                        _results.value =
                            if (error is FoodError.Unauthorized || error is FoodError.Forbidden) {
                                CatalogListState(loading = false, error = error)
                            } else {
                                CatalogListState(previous, loading = false, error = error)
                            }
                    }
                }
        }
    }

data class IngredientDetailState(
    val loading: Boolean = true,
    val selection: IngredientSelection? = null,
    val fridge: Fridge? = null,
    val error: FoodError? = null,
    val recipes: CatalogListState<RelatedRecipe> = CatalogListState(loading = false),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val saveError: FoodError? = null,
)

@HiltViewModel
class IngredientDetailViewModel
    @Inject
    constructor(
        private val repository: IngredientRepository,
        private val loadWorkspace: LoadFridgeWorkspaceUseCase,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        private val route = savedState.toRoute<IngredientDestination>()
        val action = route.action
        private val _state = MutableStateFlow(IngredientDetailState())
        val state = _state.asStateFlow()
        val quantity = savedState.getStateFlow("quantity", "1")
        val unit = savedState.getStateFlow("unit", "")

        init {
            reload()
        }

        fun reload() {
            _state.value = IngredientDetailState()
            viewModelScope.launch {
                try {
                    val selection = repository.getIngredient(route.ingredientId)
                    val fridge = if (action == IngredientAction.ADD) currentFridge() else null
                    _state.value = IngredientDetailState(loading = false, selection = selection, fridge = fridge)
                    if (action == IngredientAction.RECIPES) loadRecipes()
                } catch (error: FoodError) {
                    _state.value = IngredientDetailState(loading = false, error = error)
                }
            }
        }

        fun loadRecipes() {
            val previous = _state.value.recipes
            if (previous.loading) return
            _state.value = _state.value.copy(recipes = previous.copy(loading = true, error = null))
            viewModelScope.launch {
                try {
                    val page = repository.relatedRecipes(route.ingredientId, previous.items.size)
                    _state.value =
                        _state.value.copy(
                            recipes =
                                CatalogListState(
                                    items = previous.items + page.items,
                                    loading = false,
                                    hasMore = page.hasMore,
                                ),
                        )
                } catch (error: FoodError) {
                    val keepItems = error !is FoodError.Unauthorized && error !is FoodError.Forbidden
                    _state.value =
                        _state.value.copy(
                            recipes =
                                CatalogListState(
                                    previous.items.takeIf { keepItems }.orEmpty(),
                                    loading = false,
                                    error = error,
                                ),
                        )
                }
            }
        }

        fun changeQuantity(value: String) {
            if (!_state.value.saving) {
                savedState["quantity"] = value.take(16)
                _state.value = _state.value.copy(saveError = null)
            }
        }

        fun selectUnit(value: String) {
            if (!_state.value.saving) savedState["unit"] = value
        }

        fun save() {
            val current = _state.value
            if (current.saving || current.saved) return
            val selection = current.selection ?: return
            val fridge = current.fridge ?: return
            val amount = catalogQuantity(quantity.value)
            if (amount == null) {
                val validation = FoodError.Validation("Nhập số lượng dương, tối đa 4 chữ số thập phân.")
                _state.value = current.copy(saveError = validation)
                return
            }
            val ingredient = selection.ingredient
            val chosenUnit = unit.value.takeIf { it in selection.units } ?: ingredient.baseUnit
            val draft =
                IngredientFoodDraft(
                    fridge.id,
                    ingredient.id,
                    ingredient.name,
                    amount,
                    chosenUnit,
                )
            val fingerprint = listOf(fridge.id, ingredient.name, amount.toPlainString(), chosenUnit)
            val key =
                savedState.get<String>("requestKey").takeIf {
                    savedState.get<ArrayList<String>>("requestDraft") == fingerprint
                } ?: UUID.randomUUID().toString()
            savedState["requestDraft"] = ArrayList(fingerprint)
            savedState["requestKey"] = key
            _state.value = current.copy(saving = true, saveError = null)
            viewModelScope.launch {
                try {
                    repository.addFood(draft, key)
                    _state.value = current.copy(saved = true, saveError = null)
                } catch (error: FoodError) {
                    _state.value = current.copy(saveError = error)
                }
            }
        }

        private suspend fun currentFridge(): Fridge {
            val workspace =
                loadWorkspace().getOrElse {
                    throw when (it) {
                        is CancellationException -> it
                        is FridgeError.Unauthorized -> FoodError.Unauthorized()
                        is FridgeError.Network -> FoodError.Network()
                        is FridgeError.Forbidden -> FoodError.Forbidden()
                        else -> FoodError.Unknown()
                    }
                }
            val fridge =
                workspace.fridges.firstOrNull { it.id == workspace.activeFridgeId }
                    ?: throw FoodError.Validation("Hãy chọn một tủ lạnh trước khi thêm thực phẩm.")
            if (fridge.role == FridgeRole.VIEWER) throw FoodError.Forbidden()
            return fridge
        }
    }

private val quantityPattern = Regex("[0-9]{1,10}([.,][0-9]{1,4})?")

internal fun catalogQuantity(value: String): BigDecimal? =
    value
        .trim()
        .takeIf(quantityPattern::matches)
        ?.replace(',', '.')
        ?.toBigDecimalOrNull()
        ?.stripTrailingZeros()
        ?.takeIf { it.signum() > 0 }
