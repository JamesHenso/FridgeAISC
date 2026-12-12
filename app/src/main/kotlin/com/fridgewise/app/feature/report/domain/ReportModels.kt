package com.fridgewise.app.feature.report.domain

import androidx.compose.runtime.Immutable
import com.fridgewise.app.domain.model.Fridge
import java.time.Instant
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

enum class ReportPeriod {
    WEEK,
    MONTH,
    QUARTER,
    ALL,
}

enum class ReportCategoryMode {
    CONSUMED,
    WASTED,
}

enum class ReportBucketUnit {
    DAY,
    WEEK,
    MONTH,
}

enum class WasteSource {
    DISCARDED,
    ACTIVE_EXPIRED,
}

enum class WasteHealthLevel {
    HEALTHY,
    WARNING,
    HIGH,
}

@Immutable
data class ReportLotSummary(
    val totalActiveLots: Int,
    val expiringSoonLots: Int,
    val expiredActiveLots: Int,
    val noExpiryLots: Int,
)

@Immutable
data class CategoryPurchaseItem(
    val category: String,
    val lotCount: Int,
    val activeLotCount: Int,
    val totalValueVnd: Long,
)

@Immutable
data class CategoryBreakdownItem(
    val category: String,
    val eventCount: Int,
    val lotCount: Int,
    val totalValueVnd: Long,
    val sharePercent: Double,
)

@Immutable
data class WasteCategoryBreakdownItem(
    val category: String,
    val discardedLotCount: Int,
    val expiredActiveLotCount: Int,
    val discardedValueVnd: Long,
    val activeExpiredValueVnd: Long,
    val totalWastedValueVnd: Long,
    val sharePercent: Double,
) {
    val totalLotCount: Int
        get() = discardedLotCount + expiredActiveLotCount
}

@Immutable
data class ReportTimeBucket(
    val bucketKey: String,
    val label: String,
    val purchasedVnd: Long,
    val consumedVnd: Long,
    val discardedVnd: Long,
) {
    val hasActivity: Boolean
        get() = purchasedVnd > 0L || consumedVnd > 0L || discardedVnd > 0L
}

@Immutable
data class RecentWasteItem(
    val foodId: String,
    val name: String,
    val category: String,
    val valueVnd: Long,
    val source: WasteSource,
    val reasonCode: String?,
    val occurredAt: Instant?,
)

@Immutable
data class PreviousPeriodTotals(
    val purchasedVnd: Long,
    val consumedVnd: Long,
    val discardedVnd: Long,
)

@Immutable
data class FridgeReport(
    val fridge: Fridge,
    val period: ReportPeriod,
    val asOfDate: LocalDate,
    val totalPurchasedVnd: Long,
    val totalConsumedVnd: Long,
    val totalDiscardedVnd: Long,
    val activeExpiredValueVnd: Long,
    val lotSummary: ReportLotSummary,
    val categoryDistribution: List<CategoryPurchaseItem>,
    val consumedCategories: List<CategoryBreakdownItem>,
    val wastedCategories: List<WasteCategoryBreakdownItem>,
    val recentWasteItems: List<RecentWasteItem>,
    val bucketUnit: ReportBucketUnit,
    val timeSeries: List<ReportTimeBucket>,
    val previousPeriod: PreviousPeriodTotals?,
) {
    val totalWastedVnd: Long
        get() = totalDiscardedVnd + activeExpiredValueVnd

    /**
     * Waste rate = wasted / max(purchased, wasted) in [0f, 100f].
     * Never divides by zero.
     */
    val wasteRatePercent: Float
        get() {
            val denominator = max(totalPurchasedVnd, totalWastedVnd)
            if (denominator <= 0L) return 0f
            return ((totalWastedVnd.toDouble() / denominator.toDouble()) * 100.0)
                .toFloat()
                .coerceIn(0f, 100f)
        }

    val wasteHealthLevel: WasteHealthLevel
        get() =
            when {
                wasteRatePercent < 10f -> WasteHealthLevel.HEALTHY
                wasteRatePercent <= 25f -> WasteHealthLevel.WARNING
                else -> WasteHealthLevel.HIGH
            }

    /**
     * Percentage change of total purchased cost vs previous period.
     * Null when viewing ALL or when previous period had 0 spending.
     */
    val purchaseDeltaPercent: Int?
        get() {
            val prev = previousPeriod?.purchasedVnd ?: return null
            if (prev <= 0L) return null
            return (((totalPurchasedVnd - prev).toDouble() / prev.toDouble()) * 100.0).roundToInt()
        }

    val topPurchasedCategory: CategoryPurchaseItem?
        get() =
            categoryDistribution
                .maxWithOrNull(compareBy<CategoryPurchaseItem> { it.totalValueVnd }.thenBy { it.lotCount })

    val hasAnyActivity: Boolean
        get() =
            totalPurchasedVnd > 0L ||
                totalConsumedVnd > 0L ||
                totalWastedVnd > 0L ||
                consumedCategories.isNotEmpty() ||
                wastedCategories.isNotEmpty() ||
                categoryDistribution.isNotEmpty() ||
                recentWasteItems.isNotEmpty() ||
                timeSeries.any { it.hasActivity }

    val hasUnpricedLots: Boolean
        get() =
            categoryDistribution.any { it.lotCount > 0 && it.totalValueVnd == 0L } ||
                consumedCategories.any { it.lotCount > 0 && it.totalValueVnd == 0L } ||
                wastedCategories.any { it.totalLotCount > 0 && it.totalWastedValueVnd == 0L }

    /**
     * Effective utilization percentage in [0, 100] based on consumed vs purchased,
     * falling back to (100 - wasteRatePercent) when purchased > 0.
     */
    val utilizationPercent: Int
        get() {
            if (totalPurchasedVnd <= 0L) {
                return if (totalConsumedVnd > 0L && totalWastedVnd == 0L) 100 else 0
            }
            return (100f - wasteRatePercent).roundToInt().coerceIn(0, 100)
        }
}
