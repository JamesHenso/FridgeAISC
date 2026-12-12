package com.fridgewise.app.feature.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.feature.inventory.domain.NoAccessibleFridgesException
import com.fridgewise.app.feature.report.domain.ReportCategoryMode
import com.fridgewise.app.feature.report.domain.ReportPeriod
import com.fridgewise.app.feature.report.domain.ReportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReportViewModel
    @Inject
    constructor(
        private val repository: ReportRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ReportUiState>(ReportUiState.Loading)
        val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

        private var activePeriod: ReportPeriod = ReportPeriod.MONTH
        private var loadJob: Job? = null
        private var loadGeneration: Long = 0L

        fun refresh(isPullToRefresh: Boolean = false) {
            load(period = activePeriod, isPullToRefresh = isPullToRefresh, isPeriodSwitch = false)
        }

        fun selectPeriod(period: ReportPeriod) {
            val current = _uiState.value
            if (period == activePeriod && current is ReportUiState.Content && !current.isPeriodLoading) {
                return
            }
            activePeriod = period
            load(period = period, isPullToRefresh = false, isPeriodSwitch = true)
        }

        fun selectCategoryMode(mode: ReportCategoryMode) {
            val current = _uiState.value as? ReportUiState.Content ?: return
            if (current.selectedCategoryMode == mode) return
            _uiState.value =
                current.copy(
                    selectedCategoryMode = mode,
                    selectedCategoryName = null,
                )
        }

        fun selectBucket(index: Int) {
            val current = _uiState.value as? ReportUiState.Content ?: return
            val series = current.report.timeSeries
            if (series.isEmpty()) return
            val clamped = index.coerceIn(0, series.lastIndex)
            if (current.selectedBucketIndex == clamped) return
            _uiState.value = current.copy(selectedBucketIndex = clamped)
        }

        fun selectCategory(categoryName: String?) {
            val current = _uiState.value as? ReportUiState.Content ?: return
            val next = if (current.selectedCategoryName == categoryName) null else categoryName
            _uiState.value = current.copy(selectedCategoryName = next)
        }

        fun clearErrorMessage() {
            val current = _uiState.value as? ReportUiState.Content ?: return
            if (current.errorMessage != null) {
                _uiState.value = current.copy(errorMessage = null)
            }
        }

        private fun load(
            period: ReportPeriod,
            isPullToRefresh: Boolean,
            isPeriodSwitch: Boolean,
        ) {
            val generation = ++loadGeneration
            loadJob?.cancel()

            val existing = _uiState.value as? ReportUiState.Content
            _uiState.value =
                if (existing != null) {
                    existing.copy(
                        selectedPeriod = period,
                        isRefreshing = isPullToRefresh,
                        isPeriodLoading = isPeriodSwitch,
                        errorMessage = null,
                    )
                } else {
                    ReportUiState.Loading
                }

            loadJob =
                viewModelScope.launch {
                    try {
                        val report = repository.loadReport(period)
                        if (generation != loadGeneration) return@launch
                        val latest = _uiState.value as? ReportUiState.Content
                        val preservedMode = latest?.selectedCategoryMode ?: ReportCategoryMode.CONSUMED
                        _uiState.value =
                            ReportUiState.Content(
                                report = report,
                                selectedPeriod = period,
                                selectedCategoryMode = preservedMode,
                                selectedBucketIndex = defaultBucketIndex(report),
                                selectedCategoryName = null,
                                isRefreshing = false,
                                isPeriodLoading = false,
                                errorMessage = null,
                            )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: NoAccessibleFridgesException) {
                        if (generation != loadGeneration) return@launch
                        _uiState.value = ReportUiState.EmptyNoFridges
                    } catch (error: FridgeError.Unauthorized) {
                        if (generation != loadGeneration) return@launch
                        _uiState.value =
                            ReportUiState.Error(
                                message = error.message,
                                requiresSignIn = true,
                                selectedPeriod = period,
                            )
                    } catch (error: Exception) {
                        if (generation != loadGeneration) return@launch
                        val message =
                            error.message?.takeIf { it.isNotBlank() }
                                ?: "Không thể tải báo cáo phân tích. Vui lòng thử lại."
                        val current = _uiState.value as? ReportUiState.Content
                        _uiState.value =
                            if (current != null && (isPullToRefresh || isPeriodSwitch)) {
                                current
                                    .copy(
                                        selectedPeriod = current.report.period,
                                        isRefreshing = false,
                                        isPeriodLoading = false,
                                        errorMessage = message,
                                    ).also { activePeriod = current.report.period }
                            } else {
                                ReportUiState.Error(
                                    message = message,
                                    requiresSignIn = false,
                                    selectedPeriod = period,
                                )
                            }
                    }
                }
        }
    }
