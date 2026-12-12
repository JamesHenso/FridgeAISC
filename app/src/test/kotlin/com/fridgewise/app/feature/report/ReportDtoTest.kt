package com.fridgewise.app.feature.report

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.report.data.FridgeAnalyticsDto
import com.fridgewise.app.feature.report.data.toDomain
import com.fridgewise.app.feature.report.domain.ReportBucketUnit
import com.fridgewise.app.feature.report.domain.ReportPeriod
import com.fridgewise.app.feature.report.domain.ReportTimeBucket
import com.fridgewise.app.feature.report.domain.WasteHealthLevel
import com.fridgewise.app.feature.report.domain.WasteSource
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReportDtoTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val fridge = Fridge("fridge-1", "Tủ bếp", FridgeRole.OWNER)

    @Test
    fun `decodes full get_fridge_analytics v2 payload accurately`() {
        val payload =
            """
            {
              "fridge_id": "fridge-1",
              "as_of_date": "2026-12-12",
              "total_purchased_vnd": 1000000,
              "total_consumed_vnd": 700000,
              "total_discarded_vnd": 150000,
              "active_expired_value_vnd": 50000,
              "lot_summary": {
                "total_active_lots": 12,
                "expiring_soon_lots": 3,
                "expired_active_lots": 1,
                "no_expiry_lots": 2
              },
              "category_distribution": [
                { "category": "Thịt & Cá", "lot_count": 5, "active_lot_count": 3, "total_value_vnd": 600000 }
              ],
              "consumed_categories": [
                { "category": "Thịt & Cá", "event_count": 7, "lot_count": 4, "total_value_vnd": 500000, "share_percent": 71.4 }
              ],
              "wasted_categories": [
                {
                  "category": "Rau củ",
                  "discarded_lot_count": 2,
                  "expired_active_lot_count": 1,
                  "discarded_value_vnd": 150000,
                  "active_expired_value_vnd": 50000,
                  "total_wasted_value_vnd": 200000,
                  "share_percent": 100.0
                }
              ],
              "recent_waste_items": [
                {
                  "food_id": "food-99",
                  "name": "Cải ngọt",
                  "category": "Rau củ",
                  "value_vnd": 50000,
                  "source": "ACTIVE_EXPIRED",
                  "reason": "EXPIRED",
                  "occurred_at": "2026-12-10T00:00:00+07:00"
                },
                {
                  "food_id": "food-98",
                  "name": "Sữa chua",
                  "category": "Sữa & Trứng",
                  "value_vnd": 35000,
                  "source": "DISCARDED",
                  "reason": "OTHER: Bị tách nước",
                  "occurred_at": "2026-12-09T14:30:00Z"
                }
              ],
              "bucket_unit": "WEEK",
              "time_series": [
                { "bucket_key": "2026-W50", "label": "07/12", "purchased_vnd": 400000, "consumed_vnd": 300000, "discarded_vnd": 50000 }
              ],
              "previous_period": {
                "purchased_vnd": 800000,
                "consumed_vnd": 650000,
                "discarded_vnd": 100000
              }
            }
            """.trimIndent()

        val dto = json.decodeFromString<FridgeAnalyticsDto>(payload)
        val report = dto.toDomain(fridge = fridge, period = ReportPeriod.MONTH)

        assertEquals(LocalDate.of(2026, 12, 12), report.asOfDate)
        assertEquals(1_000_000L, report.totalPurchasedVnd)
        assertEquals(200_000L, report.totalWastedVnd)
        assertEquals(20f, report.wasteRatePercent, 0.01f)
        assertEquals(WasteHealthLevel.WARNING, report.wasteHealthLevel)
        assertEquals(25, report.purchaseDeltaPercent)
        assertEquals(ReportBucketUnit.WEEK, report.bucketUnit)
        assertEquals(1, report.consumedCategories.size)
        assertEquals(1, report.wastedCategories.size)
        assertEquals(3, report.wastedCategories.first().totalLotCount)
        assertEquals(2, report.recentWasteItems.size)
        assertEquals(WasteSource.ACTIVE_EXPIRED, report.recentWasteItems[0].source)
        assertEquals(
            "Đang quá hạn trong tủ",
            decodeWasteReason(report.recentWasteItems[0].source, report.recentWasteItems[0].reasonCode),
        )
        assertEquals(
            "Bị tách nước",
            decodeWasteReason(report.recentWasteItems[1].source, report.recentWasteItems[1].reasonCode),
        )
    }

    @Test
    fun `decodes empty and minimal backward-compatible payload safely`() {
        val payload =
            """
            {
              "fridge_id": "fridge-1",
              "as_of_date": "2026-12-12",
              "total_purchased_vnd": 0,
              "total_consumed_vnd": 0,
              "total_discarded_vnd": 0,
              "active_expired_value_vnd": 0,
              "lot_summary": {
                "total_active_lots": 0,
                "expiring_soon_lots": 0,
                "expired_active_lots": 0,
                "no_expiry_lots": 0
              },
              "category_distribution": [],
              "previous_period": null
            }
            """.trimIndent()

        val dto = json.decodeFromString<FridgeAnalyticsDto>(payload)
        val report = dto.toDomain(fridge = fridge, period = ReportPeriod.ALL)

        assertTrue(report.consumedCategories.isEmpty())
        assertTrue(report.wastedCategories.isEmpty())
        assertTrue(report.recentWasteItems.isEmpty())
        assertTrue(report.timeSeries.isEmpty())
        assertNull(report.previousPeriod)
        assertEquals(0f, report.wasteRatePercent, 0.001f)
    }

    @Test
    fun `formats currency and bucket titles cleanly`() {
        assertEquals("841.333 đ", formatVnd(841_333L))
        assertEquals("841k", formatVndCompact(841_333L))
        assertEquals("1,5tr", formatVndCompact(1_500_000L))
        assertEquals(
            "Tháng 11/2026",
            formatBucketDetailTitle(ReportTimeBucket("2026-11", "T11", 0, 0, 0), ReportBucketUnit.MONTH),
        )
    }
}
