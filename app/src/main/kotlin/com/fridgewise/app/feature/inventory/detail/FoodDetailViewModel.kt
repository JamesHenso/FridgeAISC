package com.fridgewise.app.feature.inventory.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.CalculateExpiryStatusUseCase
import com.fridgewise.app.feature.inventory.domain.ChangeFoodStockUseCase
import com.fridgewise.app.feature.inventory.domain.FoodDetail
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.GetFoodCategoriesUseCase
import com.fridgewise.app.feature.inventory.domain.GetFoodDetailUseCase
import com.fridgewise.app.feature.inventory.domain.StockChange
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.StockMutationRequest
import com.fridgewise.app.feature.inventory.domain.UpdateFoodDetailsUseCase
import com.fridgewise.app.navigation.FoodDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class FoodDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val getFoodDetail: GetFoodDetailUseCase,
        private val getCategories: GetFoodCategoriesUseCase,
        private val updateFoodDetails: UpdateFoodDetailsUseCase,
        private val changeFoodStock: ChangeFoodStockUseCase,
        private val calculateExpiry: CalculateExpiryStatusUseCase,
    ) : ViewModel() {
        private val foodId: String =
            requireNotNull(savedStateHandle.get<String>(FoodDetailDestination.ARG_FOOD_ID)) { "Missing foodId" }

        private val _uiState = MutableStateFlow<FoodDetailUiState>(FoodDetailUiState.Loading)
        val uiState: StateFlow<FoodDetailUiState> = _uiState.asStateFlow()

        private val _effects = Channel<FoodDetailEffect>(Channel.BUFFERED)
        val effects: Flow<FoodDetailEffect> = _effects.receiveAsFlow()

        /** D6: key bound to one exact payload; reused on retry, dropped on success/new payload/conflict. */
        private var pendingStock: Pair<StockMutationRequest, String>? = null
        private var lastStockChange: StockChange? = null
        private var loadJob: Job? = null

        init {
            load()
        }

        fun load() {
            loadJob?.cancel()
            val current = _uiState.value as? FoodDetailUiState.Content
            if (current == null) {
                _uiState.value = FoodDetailUiState.Loading
            } else {
                _uiState.value = current.copy(isRefreshing = true)
            }
            loadJob =
                viewModelScope.launch {
                    try {
                        val detail = getFoodDetail(foodId)
                        val latest = _uiState.value as? FoodDetailUiState.Content
                        _uiState.value = detail.toContent(latest)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        val latest = _uiState.value as? FoodDetailUiState.Content
                        _uiState.value =
                            if (latest != null && error is FoodError.Network) {
                                send(error.message)
                                latest.copy(isRefreshing = false)
                            } else {
                                error.toErrorState()
                            }
                    }
                }
        }

        fun openSheet(sheet: FoodSheet) {
            val current = _uiState.value as? FoodDetailUiState.Content ?: return
            if (!current.canEdit || current.isSubmitting) return
            if (sheet == FoodSheet.PRICE && !current.food.isPriceEditable) {
                send(FoodError.PriceLocked().message)
                return
            }
            _uiState.value = current.copy(activeSheet = sheet, sheetError = null, canRetrySubmit = false)
            if (sheet == FoodSheet.CATEGORY && current.categories.isEmpty()) loadCategories()
        }

        fun dismissSheet() {
            _uiState.update { state ->
                if (state is FoodDetailUiState.Content && !state.isSubmitting) {
                    state.copy(activeSheet = null, sheetError = null, canRetrySubmit = false)
                } else {
                    state
                }
            }
        }

        /** Any edit of the sheet input drops a stale error and the retry key (D6). */
        fun onSheetInputChanged() {
            pendingStock = null
            _uiState.update { state ->
                if (state is FoodDetailUiState.Content && !state.isSubmitting) {
                    state.copy(sheetError = null, canRetrySubmit = false)
                } else {
                    state
                }
            }
        }

        fun saveEdit(edit: FoodEdit) {
            val current = _uiState.value as? FoodDetailUiState.Content ?: return
            if (!current.canEdit || current.isSubmitting) return
            _uiState.value = current.copy(isSubmitting = true, sheetError = null)
            viewModelScope.launch {
                try {
                    val update = updateFoodDetails(current.food, edit)
                    _uiState.update { state ->
                        if (state !is FoodDetailUiState.Content) return@update state
                        val food =
                            state.food.copy(
                                name = update.name,
                                expiryDate = update.expiryDate,
                                expirySource = update.expirySource,
                                category = update.category,
                                priceVnd = update.priceVnd,
                                status = update.status,
                            )
                        state.copy(
                            food = food,
                            expiry = calculateExpiry(food.expiryDate, state.today),
                            activeSheet = null,
                            isSubmitting = false,
                        )
                    }
                    send("Đã lưu thay đổi")
                    load()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    handleSubmitError(error, isStockChange = false)
                }
            }
        }

        fun changeStock(change: StockChange) {
            val current = _uiState.value as? FoodDetailUiState.Content ?: return
            if (!current.canEdit || current.isSubmitting) return
            val request =
                try {
                    changeFoodStock.toRequest(current.food, change)
                } catch (error: FoodError) {
                    _uiState.value = current.copy(sheetError = error.message, canRetrySubmit = false)
                    return
                }
            val key =
                pendingStock?.takeIf { it.first == request }?.second ?: UUID.randomUUID().toString()
            pendingStock = request to key
            lastStockChange = change
            _uiState.value = current.copy(isSubmitting = true, sheetError = null, canRetrySubmit = false)
            viewModelScope.launch {
                try {
                    val result = changeFoodStock(current.food, change, key)
                    pendingStock = null
                    lastStockChange = null
                    _uiState.update { state ->
                        if (state !is FoodDetailUiState.Content) return@update state
                        val food = state.food.copy(qty = result.qty, status = result.status)
                        state.copy(
                            food = food,
                            canEdit = state.canEdit && result.status == FoodStatus.ACTIVE,
                            readOnlyReason = readOnlyReason(state.role, result.status) ?: state.readOnlyReason,
                            activeSheet = null,
                            isSubmitting = false,
                        )
                    }
                    send(if (request.action == StockEventType.DISCARD) "Đã bỏ đi" else "Đã cập nhật số lượng")
                    load()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    handleSubmitError(error, isStockChange = true)
                }
            }
        }

        /** E4: re-send the last stock change with the same idempotency key. */
        fun retryStockChange() {
            val change = lastStockChange ?: return
            changeStock(change)
        }

        private fun handleSubmitError(
            error: Exception,
            isStockChange: Boolean,
        ) {
            val current = _uiState.value as? FoodDetailUiState.Content ?: return
            val idle = current.copy(isSubmitting = false)
            when (error) {
                is FoodError.Unauthorized -> {
                    _uiState.value = error.toErrorState()
                }

                is FoodError.Network -> {
                    _uiState.value =
                        idle.copy(
                            sheetError = if (isStockChange) NOT_SAVED_MESSAGE else error.message,
                            canRetrySubmit = isStockChange,
                        )
                }

                is FoodError.InsufficientStock -> {
                    pendingStock = null
                    _uiState.value = idle.copy(sheetError = error.message)
                    send(error.message)
                    load()
                }

                is FoodError.Conflict -> {
                    pendingStock = null
                    _uiState.value = idle.copy(sheetError = error.message)
                }

                is FoodError.NotActive, is FoodError.Forbidden, is FoodError.NotFound -> {
                    pendingStock = null
                    _uiState.value = idle.copy(activeSheet = null)
                    send(if (error is FoodError.Forbidden) "Bạn không còn quyền sửa tủ này." else error.message)
                    load()
                }

                is FoodError -> {
                    _uiState.value = idle.copy(sheetError = error.message)
                }

                else -> {
                    _uiState.value = idle.copy(sheetError = FoodError.Unknown().message)
                }
            }
        }

        private fun loadCategories() {
            viewModelScope.launch {
                try {
                    val categories = getCategories()
                    _uiState.update { state ->
                        if (state is FoodDetailUiState.Content) state.copy(categories = categories) else state
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    _uiState.update { state ->
                        if (state is FoodDetailUiState.Content) {
                            state.copy(sheetError = error.message ?: FoodError.Unknown().message)
                        } else {
                            state
                        }
                    }
                }
            }
        }

        private fun FoodDetail.toContent(previous: FoodDetailUiState.Content?): FoodDetailUiState.Content {
            val reason = readOnlyReason(role, food.status)
            val canEdit = reason == null
            return FoodDetailUiState.Content(
                food = food,
                expiry = calculateExpiry(food.expiryDate, today),
                events = events,
                today = today,
                role = role,
                canEdit = canEdit,
                readOnlyReason = reason,
                activeSheet = previous?.activeSheet?.takeIf { canEdit },
                isSubmitting = false,
                sheetError = previous?.sheetError?.takeIf { canEdit },
                canRetrySubmit = previous?.canRetrySubmit == true && canEdit,
                categories = previous?.categories.orEmpty(),
                isRefreshing = false,
            )
        }

        private fun send(message: String) {
            _effects.trySend(FoodDetailEffect.ShowMessage(message))
        }

        private fun Exception.toErrorState(): FoodDetailUiState.Error =
            when (this) {
                is FoodError.Unauthorized -> FoodDetailUiState.Error(message, requiresSignIn = true)
                is FoodError.NotFound -> FoodDetailUiState.Error(message, canRetry = false)
                is FoodError -> FoodDetailUiState.Error(message)
                else -> FoodDetailUiState.Error(FoodError.Unknown().message)
            }

        companion object {
            const val NOT_SAVED_MESSAGE = "Chưa lưu được. Kiểm tra mạng rồi thử lại."

            internal fun readOnlyReason(
                role: FridgeRole,
                status: FoodStatus,
            ): ReadOnlyReason? =
                when {
                    status == FoodStatus.DISCARDED -> ReadOnlyReason.DISCARDED
                    status == FoodStatus.CONSUMED -> ReadOnlyReason.CONSUMED
                    role == FridgeRole.VIEWER -> ReadOnlyReason.VIEWER
                    else -> null
                }
        }
    }
