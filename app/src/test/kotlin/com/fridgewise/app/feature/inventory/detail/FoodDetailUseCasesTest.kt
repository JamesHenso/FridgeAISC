package com.fridgewise.app.feature.inventory.detail

import com.fridgewise.app.feature.inventory.detail.FoodFixtures.qty
import com.fridgewise.app.feature.inventory.domain.CalculateExpiryStatusUseCase
import com.fridgewise.app.feature.inventory.domain.ChangeFoodStockUseCase
import com.fridgewise.app.feature.inventory.domain.DiscardReason
import com.fridgewise.app.feature.inventory.domain.ExpiryStatus
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.StockChange
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.StockMutationRequest
import com.fridgewise.app.feature.inventory.domain.UpdateFoodDetailsUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class FoodDetailUseCasesTest {
    private val today = FoodFixtures.today
    private val expiry = CalculateExpiryStatusUseCase()
    private val repository = FakeFoodRepository()
    private val stock = ChangeFoodStockUseCase(repository)
    private val update = UpdateFoodDetailsUseCase(repository)
    private val yogurt = FoodFixtures.yogurtActive

    // §7.2
    @Test
    fun `expiry status boundaries match the F05 three day threshold`() {
        assertEquals(ExpiryStatus.NoDate, expiry(null, today))
        assertEquals(ExpiryStatus.Expired(1), expiry(today.minusDays(1), today))
        assertEquals(ExpiryStatus.UseToday, expiry(today, today))
        assertEquals(ExpiryStatus.ExpiringSoon(3), expiry(today.plusDays(3), today))
        assertEquals(ExpiryStatus.Fresh(4), expiry(today.plusDays(4), today))
    }

    // §7.3
    @Test
    fun `consume maps to CONSUME and rejects more than remaining`() {
        assertEquals(
            StockMutationRequest(StockEventType.CONSUME, BigDecimal("1"), null),
            stock.toRequest(yogurt, StockChange.Consume(BigDecimal("1"))),
        )
        val error =
            assertThrows(
                FoodError.Validation::class.java,
            ) { stock.toRequest(yogurt, StockChange.Consume(BigDecimal("3"))) }
        assertEquals("Chỉ còn 2 hộp — nhập tối đa 2", error.message)
    }

    @Test
    fun `recount maps to adjustment in or out and blocks zero or unchanged`() {
        assertEquals(
            StockMutationRequest(StockEventType.ADJUSTMENT_IN, qty("1"), ChangeFoodStockUseCase.RECOUNT_REASON),
            stock.toRequest(yogurt, StockChange.Recount(BigDecimal("3"))),
        )
        assertEquals(
            StockMutationRequest(StockEventType.ADJUSTMENT_OUT, qty("1"), ChangeFoodStockUseCase.RECOUNT_REASON),
            stock.toRequest(yogurt, StockChange.Recount(BigDecimal("1"))),
        )
        assertThrows(FoodError.Validation::class.java) { stock.toRequest(yogurt, StockChange.Recount(BigDecimal.ZERO)) }
        val unchanged =
            assertThrows(
                FoodError.Validation::class.java,
            ) { stock.toRequest(yogurt, StockChange.Recount(BigDecimal("2"))) }
        assertEquals("Không có thay đổi", unchanged.message)
    }

    @Test
    fun `discard sends whole remaining quantity with a coded reason`() {
        assertEquals(
            StockMutationRequest(StockEventType.DISCARD, yogurt.qty, "SPOILED"),
            stock.toRequest(yogurt, StockChange.Discard(DiscardReason.SPOILED, null)),
        )
        assertThrows(FoodError.Validation::class.java) {
            stock.toRequest(yogurt, StockChange.Discard(DiscardReason.OTHER, "  "))
        }
        assertEquals(
            "OTHER: Rơi vỡ",
            stock.toRequest(yogurt, StockChange.Discard(DiscardReason.OTHER, " Rơi vỡ ")).reason,
        )
    }

    @Test
    fun `quantities with more than four decimals are rejected without rounding`() {
        assertEquals(
            BigDecimal("0.1235"),
            stock.toRequest(yogurt, StockChange.Consume(BigDecimal("0.1235"))).delta,
        )
        val error =
            assertThrows(FoodError.Validation::class.java) {
                stock.toRequest(yogurt, StockChange.Consume(BigDecimal("0.12345")))
            }
        assertEquals("Tối đa 4 chữ số thập phân", error.message)
    }

    @Test
    fun `invalid stock change never reaches the repository`() =
        runTest {
            runCatching { stock(yogurt, StockChange.Consume(BigDecimal("9")), "key") }
            assertTrue(repository.stockCalls.isEmpty())
        }

    @Test
    fun `stock changes on a closed lot are refused`() {
        assertThrows(FoodError.NotActive::class.java) {
            stock.toRequest(FoodFixtures.milkDiscarded, StockChange.Consume(BigDecimal.ONE))
        }
    }

    // E9 + Q1
    @Test
    fun `metadata validation trims names and guards price edits`() {
        assertEquals(FoodEdit.Rename("Sữa chua dâu"), update.validate(yogurt, FoodEdit.Rename("  Sữa chua dâu ")))
        val blank = assertThrows(FoodError.Validation::class.java) { update.validate(yogurt, FoodEdit.Rename("   ")) }
        assertEquals("Tên không được để trống", blank.message)
        assertThrows(FoodError.Validation::class.java) { update.validate(yogurt, FoodEdit.Rename(yogurt.name)) }
        // Yogurt was partly consumed (settled 22.500) -> price locked.
        assertThrows(FoodError.PriceLocked::class.java) { update.validate(yogurt, FoodEdit.SetPrice(50_000)) }
        val fresh = yogurt.copy(settledValueVnd = 0)
        assertEquals(FoodEdit.SetPrice(50_000), update.validate(fresh, FoodEdit.SetPrice(50_000)))
    }

    @Test
    fun `remaining value is price minus settled and null without price`() {
        assertEquals(22_500L, yogurt.remainingValueVnd)
        assertEquals(null, FoodFixtures.riceNoExpiry.remainingValueVnd)
    }
}
