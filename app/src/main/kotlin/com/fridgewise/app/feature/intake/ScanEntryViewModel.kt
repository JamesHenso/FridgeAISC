package com.fridgewise.app.feature.intake

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.domain.usecase.SwitchActiveFridgeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ScanEntryUiState {
    data object Loading : ScanEntryUiState

    data object NoFridge : ScanEntryUiState

    data class ViewerOnly(
        val fridge: Fridge,
        val fridges: List<Fridge> = listOf(fridge),
    ) : ScanEntryUiState

    data class Ready(
        val fridge: Fridge,
        val fridges: List<Fridge> = listOf(fridge),
    ) : ScanEntryUiState

    data class Error(
        val message: String,
    ) : ScanEntryUiState
}

@HiltViewModel
class ScanEntryViewModel
    @Inject
    constructor(
        private val loadWorkspace: LoadFridgeWorkspaceUseCase,
        private val switchActiveFridge: SwitchActiveFridgeUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ScanEntryUiState>(ScanEntryUiState.Loading)
        val uiState: StateFlow<ScanEntryUiState> = _uiState.asStateFlow()

        private var refreshJob: Job? = null
        private var lastLoadedAtMillis: Long = 0L

        init {
            refreshWorkspace()
        }

        fun refreshWorkspace(forceLoading: Boolean = false) {
            if (refreshJob?.isActive == true) return

            val current = _uiState.value
            val hasResolvedWorkspace =
                current is ScanEntryUiState.Ready ||
                    current is ScanEntryUiState.ViewerOnly ||
                    current is ScanEntryUiState.NoFridge
            val isFresh =
                hasResolvedWorkspace &&
                    (System.currentTimeMillis() - lastLoadedAtMillis) < WORKSPACE_CACHE_TTL_MS
            if (!forceLoading && isFresh) return

            refreshJob =
                viewModelScope.launch {
                    if (forceLoading || current is ScanEntryUiState.Loading || current is ScanEntryUiState.Error) {
                        _uiState.value = ScanEntryUiState.Loading
                    }
                    loadWorkspace()
                        .onSuccess { workspace ->
                            lastLoadedAtMillis = System.currentTimeMillis()
                            val active =
                                workspace.fridges.firstOrNull { it.id == workspace.activeFridgeId }
                                    ?: workspace.fridges.firstOrNull()
                            _uiState.value =
                                when {
                                    active == null -> {
                                        ScanEntryUiState.NoFridge
                                    }

                                    active.role == FridgeRole.VIEWER -> {
                                        ScanEntryUiState.ViewerOnly(active, workspace.fridges)
                                    }

                                    else -> {
                                        ScanEntryUiState.Ready(active, workspace.fridges)
                                    }
                                }
                        }.onFailure { err ->
                            if (!hasResolvedWorkspace || forceLoading) {
                                _uiState.value =
                                    ScanEntryUiState.Error(
                                        err.message?.takeIf { it.isNotBlank() }
                                            ?: "Không thể kiểm tra tủ lạnh hiện tại.",
                                    )
                            }
                        }
                }
        }

        private companion object {
            const val WORKSPACE_CACHE_TTL_MS = 30_000L
        }

        fun switchFridge(fridgeId: String) {
            val previousState = _uiState.value
            val (activeFridge, fridges) =
                when (previousState) {
                    is ScanEntryUiState.Ready -> previousState.fridge to previousState.fridges
                    is ScanEntryUiState.ViewerOnly -> previousState.fridge to previousState.fridges
                    else -> return
                }
            if (fridgeId == activeFridge.id) return
            val target = fridges.firstOrNull { it.id == fridgeId } ?: return

            _uiState.value =
                if (target.role == FridgeRole.VIEWER) {
                    ScanEntryUiState.ViewerOnly(target, fridges)
                } else {
                    ScanEntryUiState.Ready(target, fridges)
                }

            viewModelScope.launch {
                switchActiveFridge(fridgeId)
                    .onFailure {
                        _uiState.value = previousState
                    }
            }
        }
    }
