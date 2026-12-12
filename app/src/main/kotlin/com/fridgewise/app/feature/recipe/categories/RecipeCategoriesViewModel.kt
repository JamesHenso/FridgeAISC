package com.fridgewise.app.feature.recipe.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipeCategoriesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface RecipeCategoriesUiState {
    data object Loading : RecipeCategoriesUiState

    data class Content(
        val categories: List<RecipeCategory>,
        val isRefreshing: Boolean = false,
    ) : RecipeCategoriesUiState

    data object Empty : RecipeCategoriesUiState

    data class Error(
        val message: String,
        /** E3: the session is gone; the screen offers "Đăng nhập lại" instead of retry. */
        val requiresSignIn: Boolean = false,
    ) : RecipeCategoriesUiState
}

@HiltViewModel
class RecipeCategoriesViewModel
    @Inject
    constructor(
        private val getCategories: GetRecipeCategoriesUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<RecipeCategoriesUiState>(RecipeCategoriesUiState.Loading)
        val uiState: StateFlow<RecipeCategoriesUiState> = _uiState.asStateFlow()

        init {
            load()
        }

        fun retry() = load()

        fun refresh() {
            val current = _uiState.value as? RecipeCategoriesUiState.Content ?: return load()
            if (current.isRefreshing) return
            _uiState.value = current.copy(isRefreshing = true)
            viewModelScope.launch {
                try {
                    _uiState.value = getCategories().toState()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    // VM5: a failed refresh keeps the categories already on screen.
                    _uiState.update { state ->
                        if (exception.isUnauthorized()) {
                            exception.toErrorState()
                        } else {
                            (state as? RecipeCategoriesUiState.Content)?.copy(isRefreshing = false) ?: state
                        }
                    }
                }
            }
        }

        private fun load() {
            _uiState.value = RecipeCategoriesUiState.Loading
            viewModelScope.launch {
                _uiState.value =
                    try {
                        getCategories().toState()
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        exception.toErrorState()
                    }
            }
        }

        private fun List<RecipeCategory>.toState(): RecipeCategoriesUiState =
            if (isEmpty()) RecipeCategoriesUiState.Empty else RecipeCategoriesUiState.Content(this)

        private fun Exception.isUnauthorized() =
            (this as? RecipeCatalogException)?.error == RecipeCatalogError.Unauthorized

        private fun Exception.toErrorState(): RecipeCategoriesUiState.Error =
            if (isUnauthorized()) {
                RecipeCategoriesUiState.Error(SESSION_EXPIRED, requiresSignIn = true)
            } else {
                RecipeCategoriesUiState.Error(LOAD_FAILED)
            }

        companion object {
            const val LOAD_FAILED = "Không tải được danh mục. Thử lại."
            const val SESSION_EXPIRED = "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
        }
    }
