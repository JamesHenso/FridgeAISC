package com.fridgewise.app.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FoodInputValidationTest {
    @Test
    fun `unit normalizes known spellings and preserves measuring spoon case and custom units`() {
        mapOf(" KG " to "kg", " LIT " to "lít", " M " to "M", " m " to "m", " Hộp giấy " to "Hộp giấy")
            .forEach { (raw, normalized) ->
                assertEquals(FoodFieldResult.Valid(normalized), FoodInputValidation.unit(raw))
            }
        assertEquals(FoodFieldResult.Invalid(FoodFieldError.REQUIRED), FoodInputValidation.unit(" "))
        assertEquals(FoodFieldResult.Valid(null), FoodInputValidation.unit("", required = false))
        assertEquals(FoodFieldResult.Invalid(FoodFieldError.INVALID_UNIT), FoodInputValidation.unit("hộp\nmới"))
    }

    @Test
    fun `date parses calendar dates strictly and requires an explicit day month order for OCR`() {
        val leapDay = FoodFieldResult.Valid(LocalDate.of(2028, 2, 29))
        assertEquals(leapDay, FoodInputValidation.date("2028-02-29"))
        assertEquals(leapDay, FoodInputValidation.date("29/02/2028", allowVietnameseFormat = true))
        assertEquals(
            FoodFieldResult.Valid(LocalDate.of(2026, 4, 3)),
            FoodInputValidation.date("3/4/2026", allowVietnameseFormat = true),
        )
        listOf("03/04/2026", "2026-02-29", "2026-02-31", "0000-01-01", "2026-12-01T00:00:00Z")
            .forEach {
                assertEquals(
                    FoodFieldResult.Invalid(FoodFieldError.INVALID_DATE),
                    FoodInputValidation.date(it),
                )
            }
        assertEquals(
            FoodFieldResult.Invalid(FoodFieldError.INVALID_DATE),
            FoodInputValidation.date("31/04/2026", allowVietnameseFormat = true),
        )
        assertEquals(FoodFieldResult.Valid(null), FoodInputValidation.date(" "))
        assertEquals(FoodFieldResult.Invalid(FoodFieldError.REQUIRED), FoodInputValidation.date("", required = true))
    }

    @Test
    fun `price accepts whole VND values up to bigint max and rejects ambiguous grouping`() {
        mapOf(
            "0" to 0L,
            "25.000 đ" to 25_000L,
            "25\u202f000 VNĐ" to 25_000L,
            Long.MAX_VALUE.toString() to Long.MAX_VALUE,
        ).forEach { (raw, normalized) ->
            assertEquals(FoodFieldResult.Valid(normalized), FoodInputValidation.price(raw))
        }
        listOf("-1", "+5", "1,50", "25,000", "1.00", "2e4", "1.200 300", "đ")
            .forEach {
                assertEquals(
                    FoodFieldResult.Invalid(FoodFieldError.INVALID_PRICE),
                    FoodInputValidation.price(it),
                )
            }
        assertEquals(
            FoodFieldResult.Invalid(FoodFieldError.PRICE_OUT_OF_RANGE),
            FoodInputValidation.price("9.223.372.036.854.775.808"),
        )
        assertEquals(FoodFieldResult.Valid(null), FoodInputValidation.price(" "))
        assertEquals(FoodFieldResult.Invalid(FoodFieldError.REQUIRED), FoodInputValidation.price("", required = true))
    }
}
