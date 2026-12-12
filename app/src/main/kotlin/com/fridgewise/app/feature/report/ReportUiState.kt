package com.fridgewise.app.feature.report

import androidx.compose.runtime.Immutable
import com.fridgewise.app.feature.report.domain.FridgeReport
import com.fridgewise.app.feature.report.domain.ReportCategoryMode
import com.fridgewise.app.feature.report.domain.ReportPeriod

sealed interface ReportUiState {
    data object Loading : ReportUiState

    data object EmptyNoFridges : ReportUiState

    @Immutable
    data class Error(
        val message: String,
        val requiresSignIn: Boolean = false,
        val selectedPeriod: ReportPeriod = ReportPeriod.MONTH,
    ) : ReportUiState

    @Immutable
    data class Content(
        val report: FridgeReport,
        val selectedPeriod: ReportPeriod = report.period,
        val selectedCategoryMode: ReportCategoryMode = ReportCategoryMode.CONSUMED,
        val selectedBucketIndex: Int = defaultBucketIndex(report),
        val selectedCategoryName: String? = null,
        val isRefreshing: Boolean = false,
        val isPeriodLoading: Boolean = false,
        val errorMessage: String? = null,
    ) : ReportUiState
}

internal fun defaultBucketIndex(report: FridgeReport): Int {
    val series = report.timeSeries
    if (series.isEmpty()) return 0
    val lastActive = series.indexOfLast { it.hasActivity }
    return if (lastActive >= 0) lastActive else series.lastIndex
}
