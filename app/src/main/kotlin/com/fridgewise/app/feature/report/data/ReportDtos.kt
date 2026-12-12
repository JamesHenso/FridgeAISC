package com.fridgewise.app.feature.report.data

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.feature.report.domain.CategoryBreakdownItem
import com.fridgewise.app.feature.report.domain.CategoryPurchaseItem
import com.fridgewise.app.feature.report.domain.FridgeReport
import com.fridgewise.app.feature.report.domain.PreviousPeriodTotals
import com.fridgewise.app.feature.report.domain.RecentWasteItem
import com.fridgewise.app.feature.report.domain.ReportBucketUnit
import com.fridgewise.app.feature.report.domain.ReportLotSummary
import com.fridgewise.app.feature.report.domain.ReportPeriod
import com.fridgewise.app.feature.report.domain.ReportTimeBucket
import com.fridgewise.app.feature.report.domain.WasteCategoryBreakdownItem
import com.fridgewise.app.feature.report.domain.WasteSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

@Serializable
data class FridgeAnalyticsDto(
    @SerialName("fridge_id") val fridgeId: String = "",
    @SerialName("as_of_date") val asOfDate: String = "",
    @SerialName("total_purchased_vnd") val totalPurchasedVnd: Long = 0L,
    @SerialName("total_consumed_vnd") val totalConsumedVnd: Long = 0L,
    @SerialName("total_discarded_vnd") val totalDiscardedVnd: Long = 0L,
    @SerialName("active_expired_value_vnd") val activeExpiredValueVnd: Long = 0L,
    @SerialName("lot_summary") val lotSummary: LotSummaryDto = LotSummaryDto(),
    @SerialName("category_distribution") val categoryDistribution: List<CategoryPurchaseDto> = emptyList(),
    @SerialName("consumed_categories") val consumedCategories: List<ConsumedCategoryDto> = emptyList(),
    @SerialName("wasted_categories") val wastedCategories: List<WastedCategoryDto> = emptyList(),
    @SerialName("recent_waste_items") val recentWasteItems: List<RecentWasteItemDto> = emptyList(),
    @SerialName("bucket_unit") val bucketUnit: String = "MONTH",
    @SerialName("time_series") val timeSeries: List<TimeBucketDto> = emptyList(),
    @SerialName("previous_period") val previousPeriod: PreviousPeriodDto? = null,
)

@Serializable
data class LotSummaryDto(
    @SerialName("total_active_lots") val totalActiveLots: Int = 0,
    @SerialName("expiring_soon_lots") val expiringSoonLots: Int = 0,
    @SerialName("expired_active_lots") val expiredActiveLots: Int = 0,
    @SerialName("no_expiry_lots") val noExpiryLots: Int = 0,
)

@Serializable
data class CategoryPurchaseDto(
    @SerialName("category") val category: String = "Khác",
    @SerialName("lot_count") val lotCount: Int = 0,
    @SerialName("active_lot_count") val activeLotCount: Int = 0,
    @SerialName("total_value_vnd") val totalValueVnd: Long = 0L,
)

@Serializable
data class ConsumedCategoryDto(
    @SerialName("category") val category: String = "Khác",
    @SerialName("event_count") val eventCount: Int = 0,
    @SerialName("lot_count") val lotCount: Int = 0,
    @SerialName("total_value_vnd") val totalValueVnd: Long = 0L,
    @SerialName("share_percent") val sharePercent: Double = 0.0,
)

@Serializable
data class WastedCategoryDto(
    @SerialName("category") val category: String = "Khác",
    @SerialName("discarded_lot_count") val discardedLotCount: Int = 0,
    @SerialName("expired_active_lot_count") val expiredActiveLotCount: Int = 0,
    @SerialName("discarded_value_vnd") val discardedValueVnd: Long = 0L,
    @SerialName("active_expired_value_vnd") val activeExpiredValueVnd: Long = 0L,
    @SerialName("total_wasted_value_vnd") val totalWastedValueVnd: Long = 0L,
    @SerialName("share_percent") val sharePercent: Double = 0.0,
)

@Serializable
data class RecentWasteItemDto(
    @SerialName("food_id") val foodId: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("category") val category: String = "Khác",
    @SerialName("value_vnd") val valueVnd: Long = 0L,
    @SerialName("source") val source: String = "DISCARDED",
    @SerialName("reason") val reason: String? = null,
    @SerialName("occurred_at") val occurredAt: String? = null,
)

@Serializable
data class TimeBucketDto(
    @SerialName("bucket_key") val bucketKey: String = "",
    @SerialName("label") val label: String = "",
    @SerialName("purchased_vnd") val purchasedVnd: Long = 0L,
    @SerialName("consumed_vnd") val consumedVnd: Long = 0L,
    @SerialName("discarded_vnd") val discardedVnd: Long = 0L,
)

@Serializable
data class PreviousPeriodDto(
    @SerialName("purchased_vnd") val purchasedVnd: Long = 0L,
    @SerialName("consumed_vnd") val consumedVnd: Long = 0L,
    @SerialName("discarded_vnd") val discardedVnd: Long = 0L,
)

fun FridgeAnalyticsDto.toDomain(
    fridge: Fridge,
    period: ReportPeriod,
    fallbackDate: LocalDate = LocalDate.now(),
): FridgeReport =
    FridgeReport(
        fridge = fridge,
        period = period,
        asOfDate = runCatching { LocalDate.parse(asOfDate) }.getOrDefault(fallbackDate),
        totalPurchasedVnd = totalPurchasedVnd.coerceAtLeast(0L),
        totalConsumedVnd = totalConsumedVnd.coerceAtLeast(0L),
        totalDiscardedVnd = totalDiscardedVnd.coerceAtLeast(0L),
        activeExpiredValueVnd = activeExpiredValueVnd.coerceAtLeast(0L),
        lotSummary =
            ReportLotSummary(
                totalActiveLots = lotSummary.totalActiveLots.coerceAtLeast(0),
                expiringSoonLots = lotSummary.expiringSoonLots.coerceAtLeast(0),
                expiredActiveLots = lotSummary.expiredActiveLots.coerceAtLeast(0),
                noExpiryLots = lotSummary.noExpiryLots.coerceAtLeast(0),
            ),
        categoryDistribution =
            categoryDistribution.map { dto ->
                CategoryPurchaseItem(
                    category = dto.category.ifBlank { "Khác" },
                    lotCount = dto.lotCount.coerceAtLeast(0),
                    activeLotCount = dto.activeLotCount.coerceAtLeast(0),
                    totalValueVnd = dto.totalValueVnd.coerceAtLeast(0L),
                )
            },
        consumedCategories =
            consumedCategories.map { dto ->
                CategoryBreakdownItem(
                    category = dto.category.ifBlank { "Khác" },
                    eventCount = dto.eventCount.coerceAtLeast(0),
                    lotCount = dto.lotCount.coerceAtLeast(0),
                    totalValueVnd = dto.totalValueVnd.coerceAtLeast(0L),
                    sharePercent = dto.sharePercent.coerceIn(0.0, 100.0),
                )
            },
        wastedCategories =
            wastedCategories.map { dto ->
                WasteCategoryBreakdownItem(
                    category = dto.category.ifBlank { "Khác" },
                    discardedLotCount = dto.discardedLotCount.coerceAtLeast(0),
                    expiredActiveLotCount = dto.expiredActiveLotCount.coerceAtLeast(0),
                    discardedValueVnd = dto.discardedValueVnd.coerceAtLeast(0L),
                    activeExpiredValueVnd = dto.activeExpiredValueVnd.coerceAtLeast(0L),
                    totalWastedValueVnd = dto.totalWastedValueVnd.coerceAtLeast(0L),
                    sharePercent = dto.sharePercent.coerceIn(0.0, 100.0),
                )
            },
        recentWasteItems =
            recentWasteItems.map { dto ->
                RecentWasteItem(
                    foodId = dto.foodId,
                    name = dto.name,
                    category = dto.category.ifBlank { "Khác" },
                    valueVnd = dto.valueVnd.coerceAtLeast(0L),
                    source =
                        when (dto.source.uppercase()) {
                            "ACTIVE_EXPIRED" -> WasteSource.ACTIVE_EXPIRED
                            else -> WasteSource.DISCARDED
                        },
                    reasonCode = dto.reason?.takeIf { it.isNotBlank() },
                    occurredAt = dto.occurredAt?.let(::parseInstantOrNull),
                )
            },
        bucketUnit =
            when (bucketUnit.uppercase()) {
                "DAY" -> ReportBucketUnit.DAY
                "WEEK" -> ReportBucketUnit.WEEK
                else -> ReportBucketUnit.MONTH
            },
        timeSeries =
            timeSeries.map { dto ->
                ReportTimeBucket(
                    bucketKey = dto.bucketKey,
                    label = dto.label,
                    purchasedVnd = dto.purchasedVnd.coerceAtLeast(0L),
                    consumedVnd = dto.consumedVnd.coerceAtLeast(0L),
                    discardedVnd = dto.discardedVnd.coerceAtLeast(0L),
                )
            },
        previousPeriod =
            previousPeriod?.let { prev ->
                PreviousPeriodTotals(
                    purchasedVnd = prev.purchasedVnd.coerceAtLeast(0L),
                    consumedVnd = prev.consumedVnd.coerceAtLeast(0L),
                    discardedVnd = prev.discardedVnd.coerceAtLeast(0L),
                )
            },
    )

private fun parseInstantOrNull(raw: String): Instant? =
    runCatching { OffsetDateTime.parse(raw).toInstant() }
        .recoverCatching { Instant.parse(raw) }
        .getOrNull()
