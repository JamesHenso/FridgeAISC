package com.fridgewise.app.feature.recipe.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailabilityItem
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailError
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailException
import com.fridgewise.app.feature.recipe.domain.model.RecipeIngredientItem
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import com.fridgewise.app.navigation.RecipeDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PantryTab {
    HAVE,
    NEED,
}

sealed interface PantryState {
    data object Loading : PantryState

    data object NoActiveFridge : PantryState

    data class Error(
        val message: UiText,
    ) : PantryState

    data class Ready(
        val itemsById: Map<String, IngredientAvailabilityItem>,
        val isRefreshing: Boolean = false,
    ) : PantryState
}

sealed interface RecipeDetailUiState {
    data object Loading : RecipeDetailUiState

    data object NotFound : RecipeDetailUiState

    data class Content(
        val recipe: Recipe,
        val isFavorite: Boolean = false,
        val isFavoriteUpdating: Boolean = false,
        val checkedIngredientIds: Set<String> = emptySet(),
        val completedStepIndices: Set<Int> = emptySet(),
        val baseServings: Int? = null,
        val servings: Int? = null,
        val pantry: PantryState = PantryState.Loading,
        val selectedTab: PantryTab? = null,
    ) : RecipeDetailUiState {
        /** Display scale factor for `quantity_num` rows; 1 when servings cannot scale. */
        val scaleFactor: Double
            get() =
                if (baseServings != null && servings != null && baseServings > 0) {
                    servings.toDouble() / baseServings
                } else {
                    1.0
                }
    }

    data class Error(
        val message: UiText,
    ) : RecipeDetailUiState
}

/** Splits recipe ingredient rows into pantry tabs, keeping the recipe's sort order. */
internal object PantryBucketing {
    fun tabOf(
        item: RecipeIngredientItem,
        itemsById: Map<String, IngredientAvailabilityItem>,
    ): PantryTab =
        when (itemsById[item.id]?.availability ?: IngredientAvailability.POSSIBLY_AVAILABLE) {
            IngredientAvailability.AVAILABLE,
            IngredientAvailability.POSSIBLY_AVAILABLE,
            -> PantryTab.HAVE

            IngredientAvailability.INSUFFICIENT,
            IngredientAvailability.MISSING,
            -> PantryTab.NEED
        }

    /** Returns (HAVE items, NEED items); entries with no availability match count as HAVE. */
    fun split(
        items: List<RecipeIngredientItem>,
        itemsById: Map<String, IngredientAvailabilityItem>,
    ): Pair<List<RecipeIngredientItem>, List<RecipeIngredientItem>> =
        items.partition { tabOf(it, itemsById) == PantryTab.HAVE }

    fun defaultTab(
        items: List<RecipeIngredientItem>,
        itemsById: Map<String, IngredientAvailabilityItem>,
    ): PantryTab =
        if (items.any { tabOf(it, itemsById) == PantryTab.NEED }) {
            PantryTab.NEED
        } else {
            PantryTab.HAVE
        }

    /**
     * Preparation progress (ticked, total). When pantry data exists only NEED
     * rows are tickable, so it counts ticked NEED items; without pantry data all
     * rows are tickable and counted. Ticked items that moved to HAVE are ignored.
     */
    fun progress(
        items: List<RecipeIngredientItem>,
        itemsById: Map<String, IngredientAvailabilityItem>?,
        checkedIds: Set<String>,
    ): Pair<Int, Int> {
        if (itemsById == null) {
            return items.count { it.id in checkedIds } to items.size
        }
        val need = items.filter { tabOf(it, itemsById) == PantryTab.NEED }
        return need.count { it.id in checkedIds } to need.size
    }

    /**
     * Header counter for the ingredients card. With pantry data it reports how
     * many ingredients the fridge already has (HaveCount = HAVE bucket / total);
     * without it, preparation progress over all tickable rows (Prepared).
     */
    sealed interface HeaderCounter {
        data class HaveCount(
            val have: Int,
            val total: Int,
        ) : HeaderCounter

        data class Prepared(
            val done: Int,
            val total: Int,
        ) : HeaderCounter
    }

    fun headerCounter(
        items: List<RecipeIngredientItem>,
        itemsById: Map<String, IngredientAvailabilityItem>?,
        checkedIds: Set<String>,
    ): HeaderCounter {
        if (itemsById == null) {
            return HeaderCounter.Prepared(items.count { it.id in checkedIds }, items.size)
        }
        return HeaderCounter.HaveCount(
            have = items.count { tabOf(it, itemsById) == PantryTab.HAVE },
            total = items.size,
        )
    }
}

@HiltViewModel
class RecipeDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: RecipeRepository,
    ) : ViewModel() {
        private val recipeId: String =
            requireNotNull(savedStateHandle.get<String>(RecipeDetailDestination.ARG_RECIPE_ID)) {
                "Missing recipeId"
            }

        private val _uiState = MutableStateFlow<RecipeDetailUiState>(RecipeDetailUiState.Loading)
        val uiState: StateFlow<RecipeDetailUiState> = _uiState.asStateFlow()

        private var loadJob: Job? = null
        private var pantryJob: Job? = null
        private var resumedOnce = false

        init {
            load()
        }

        fun retry() {
            load()
        }

        fun retryPantry() {
            val content = _uiState.value as? RecipeDetailUiState.Content ?: return
            pantryJob?.cancel()
            pantryJob =
                viewModelScope.launch {
                    refreshPantry(content.servings)
                }
        }

        fun onResume() {
            if (!resumedOnce) {
                resumedOnce = true
                return
            }
            retryPantry()
        }

        fun selectTab(tab: PantryTab) {
            _uiState.update { state ->
                (state as? RecipeDetailUiState.Content)?.copy(selectedTab = tab) ?: state
            }
        }

        fun setServings(value: Int) {
            val content = _uiState.value as? RecipeDetailUiState.Content ?: return
            content.baseServings ?: return
            val clamped = value.coerceIn(MIN_SERVINGS, maxOf(MAX_SERVINGS, content.baseServings))
            if (clamped == content.servings) return
            _uiState.update { state ->
                (state as? RecipeDetailUiState.Content)?.copy(servings = clamped) ?: state
            }
            pantryJob?.cancel()
            pantryJob =
                viewModelScope.launch {
                    delay(SERVINGS_DEBOUNCE_MS)
                    refreshPantry(clamped)
                }
        }

        fun toggleIngredient(ingredientId: String) {
            _uiState.update { state ->
                val content = state as? RecipeDetailUiState.Content ?: return@update state
                val updated =
                    if (ingredientId in content.checkedIngredientIds) {
                        content.checkedIngredientIds - ingredientId
                    } else {
                        content.checkedIngredientIds + ingredientId
                    }
                content.copy(checkedIngredientIds = updated)
            }
        }

        fun toggleStep(stepIndex: Int) {
            _uiState.update { state ->
                val content = state as? RecipeDetailUiState.Content ?: return@update state
                val updated =
                    if (stepIndex in content.completedStepIndices) {
                        content.completedStepIndices - stepIndex
                    } else {
                        content.completedStepIndices + stepIndex
                    }
                content.copy(completedStepIndices = updated)
            }
        }

        private fun load() {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    _uiState.value = RecipeDetailUiState.Loading
                    try {
                        val (recipe, pantry) =
                            coroutineScope {
                                val detailDeferred = async { repository.getRecipeDetail(recipeId) }
                                val availabilityDeferred =
                                    async {
                                        fetchPantryState(servings = null)
                                    }
                                detailDeferred.await() to availabilityDeferred.await()
                            }
                        _uiState.value =
                            RecipeDetailUiState.Content(
                                recipe = recipe,
                                baseServings = recipe.servings.takeIf { it > 0 },
                                servings = recipe.servings.takeIf { it > 0 },
                                pantry = pantry,
                            )
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        _uiState.value =
                            when ((exception as? RecipeDetailException)?.error) {
                                RecipeDetailError.NotFound -> {
                                    RecipeDetailUiState.NotFound
                                }

                                RecipeDetailError.Network -> {
                                    RecipeDetailUiState.Error(
                                        UiText.Resource(R.string.recipe_search_network_error),
                                    )
                                }

                                RecipeDetailError.Unauthorized -> {
                                    RecipeDetailUiState.Error(
                                        UiText.Resource(R.string.recipe_search_access_error),
                                    )
                                }

                                else -> {
                                    RecipeDetailUiState.Error(
                                        UiText.Resource(R.string.recipe_detail_load_error),
                                    )
                                }
                            }
                    }
                }
        }

        private suspend fun refreshPantry(servings: Int?) {
            if (_uiState.value !is RecipeDetailUiState.Content) return
            _uiState.update { state ->
                (state as? RecipeDetailUiState.Content)?.let { content ->
                    content.copy(
                        pantry =
                            when (val pantry = content.pantry) {
                                is PantryState.Ready -> pantry.copy(isRefreshing = true)
                                else -> PantryState.Loading
                            },
                    )
                } ?: state
            }
            val pantry = fetchPantryState(servings)
            _uiState.update { state ->
                (state as? RecipeDetailUiState.Content)?.copy(pantry = pantry) ?: state
            }
        }

        private suspend fun fetchPantryState(servings: Int?): PantryState =
            try {
                when (
                    val availability =
                        repository.getRecipeAvailability(recipeId = recipeId, servings = servings)
                ) {
                    is RecipeAvailability.Matched -> {
                        PantryState.Ready(
                            itemsById =
                                availability.items.associateBy(
                                    IngredientAvailabilityItem::recipeIngredientId,
                                ),
                        )
                    }

                    is RecipeAvailability.NoActiveFridge -> {
                        PantryState.NoActiveFridge
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                PantryState.Error(pantryErrorMessage(exception))
            }

        private fun pantryErrorMessage(exception: Exception): UiText =
            if ((exception as? RecipeDetailException)?.error == RecipeDetailError.Unauthorized) {
                UiText.Resource(R.string.recipe_search_access_error)
            } else {
                UiText.Resource(R.string.recipe_pantry_error)
            }

        private companion object {
            const val MIN_SERVINGS = 1
            const val MAX_SERVINGS = 20
            const val SERVINGS_DEBOUNCE_MS = 300L
        }
    }
