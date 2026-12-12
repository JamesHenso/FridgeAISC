package com.fridgewise.app.feature.inventory.detail

import com.fridgewise.app.feature.inventory.detail.FoodFixtures.qty
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.StockEvent
import com.fridgewise.app.feature.inventory.domain.StockEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** F23-C: the quantity card is summed from the ledger, not `initial − qty` (bug found by FoodDetailLiveTest). */
class LotSummaryTest {
    private val at = Instant.parse("2026-12-02T15:31:00Z")

    private fun event(
        type: StockEventType,
        delta: String,
        reason: String? = null,
    ) = StockEvent(type.name, type, qty(delta), "hộp", "Trí", reason, at)

    // Ledger of the live smoke test: nhập 4 → dùng 1 → sửa +1 → bỏ đi 4 (Hết hạn), newest first.
    private val discardedEvents =
        listOf(
            event(StockEventType.DISCARD, "-4", "EXPIRED"),
            event(StockEventType.ADJUSTMENT_IN, "1", "RECOUNT"),
            event(StockEventType.CONSUME, "-1"),
            event(StockEventType.PURCHASE, "4"),
        )

    @Test
    fun discardedLotReportsWhatWasDiscardedNotInitialMinusCurrent() {
        val lot = FoodFixtures.yogurtActive.copy(qty = qty("0"), status = FoodStatus.DISCARDED)

        val summary = lotSummary(lot, discardedEvents)

        assertEquals("Đã bỏ đi 4 hộp", summary.title)
        assertEquals("Đã dùng 1 hộp · Sửa số lượng +1 hộp", summary.lines[0])
        assertTrue(summary.lines[1], summary.lines[1].startsWith("Bỏ đi lúc "))
        assertTrue(summary.lines[1], summary.lines[1].endsWith(" · Hết hạn"))
        assertEquals(2, summary.lines.size)
    }

    @Test
    fun discardedLotWithoutOtherUsageShowsOnlyWhenAndWhy() {
        val lot = FoodFixtures.milkDiscarded
        val events = listOf(event(StockEventType.DISCARD, "-1", "OTHER: Rơi vỡ"), event(StockEventType.PURCHASE, "1"))

        val summary = lotSummary(lot, events)

        assertEquals("Đã bỏ đi 1 hộp", summary.title)
        assertEquals(1, summary.lines.size)
        assertTrue(summary.lines[0].endsWith(" · Rơi vỡ"))
    }

    @Test
    fun activeLotCountsConsumedAndNetRecountSeparately() {
        // Còn 2/4: dùng 1 + 2, sửa −1 rồi +2 (net +1). initial − qty = 2 would be wrong.
        val events =
            listOf(
                event(StockEventType.ADJUSTMENT_IN, "2", "RECOUNT"),
                event(StockEventType.ADJUSTMENT_OUT, "1", "RECOUNT"),
                event(StockEventType.CONSUME, "-2"),
                event(StockEventType.CONSUME, "-1"),
                event(StockEventType.PURCHASE, "4"),
            )

        val summary = lotSummary(FoodFixtures.yogurtActive, events)

        assertEquals("Còn 2 hộp", summary.title)
        assertTrue(summary.lines[0], summary.lines[0].startsWith("Đã dùng 3 hộp từ "))
        assertTrue(summary.lines[0], summary.lines[0].endsWith(" · Sửa số lượng +1 hộp"))
        assertEquals("Còn lại 22.500 ₫ giá trị", summary.lines[1])
    }

    @Test
    fun consumedLotSaysUsedUp() {
        val lot = FoodFixtures.yogurtActive.copy(qty = qty("0"), status = FoodStatus.CONSUMED)
        val events = listOf(event(StockEventType.CONSUME, "-4"), event(StockEventType.PURCHASE, "4"))

        assertEquals(LotSummary("Đã dùng hết", listOf("Đã dùng 4 hộp")), lotSummary(lot, events))
    }
}
