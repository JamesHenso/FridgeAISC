package com.fridgewise.app.feature.report.domain

interface ReportRepository {
    suspend fun loadReport(period: ReportPeriod): FridgeReport
}
