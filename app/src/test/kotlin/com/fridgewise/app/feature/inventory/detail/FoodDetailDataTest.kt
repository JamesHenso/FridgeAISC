package com.fridgewise.app.feature.inventory.detail

import com.fridgewise.app.feature.inventory.data.FoodDto
import com.fridgewise.app.feature.inventory.data.FoodErrorMapper
import com.fridgewise.app.feature.inventory.data.FoodMetadataUpdateDto
import com.fridgewise.app.feature.inventory.data.StockEventDto
import com.fridgewise.app.feature.inventory.data.StockMutationDto
import com.fridgewise.app.feature.inventory.data.SupabaseFoodRepository
import com.fridgewise.app.feature.inventory.domain.ConversionStatus
import com.fridgewise.app.feature.inventory.domain.DEFAULT_FOOD_CATEGORY
import com.fridgewise.app.feature.inventory.domain.ExpirySource
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.StockEventType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** Contract §7.5. */
class FoodDetailDataTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes a food row with nulls and decimal quantities`() {
        val dto =
            json.decodeFromString<FoodDto>(
                """
                {"id":"rice","fridge_id":"f1","name":"Gạo","fallback_category":"Khác",
                 "initial_qty_display":5,"qty_display":2.5,"unit_display":"kg","conversion_status":"UNKNOWN",
                 "expiry_date":null,"expiry_source":"NONE","purchased_at":"2026-11-25T03:00:00+00:00",
                 "price_vnd":null,"settled_value_vnd":0,"status":"ACTIVE",
                 "updated_at":"2026-11-29T10:00:00.123456+00:00"}
                """.trimIndent(),
            )
        val food = dto.toDomain()
        assertEquals(0, BigDecimal("2.5").compareTo(food.qty))
        assertEquals(ConversionStatus.UNKNOWN, food.conversionStatus)
        assertNull(food.expiryDate)
        assertNull(food.priceVnd)
        assertEquals(DEFAULT_FOOD_CATEGORY, food.category)
    }

    @Test
    fun `decodes stock events and marks former members`() {
        val dto =
            json.decodeFromString<StockEventDto>(
                """{"id":"e1","event_type":"DISCARD","delta_qty_display":-2,"unit_display":"hộp",
                   "actor_id":"gone","reason":"OTHER: Rơi vỡ","created_at":"2026-11-29T10:00:00+00:00"}""",
            )
        val event = dto.toDomain(mapOf("u1" to "Trí"))!!
        assertEquals(StockEventType.DISCARD, event.type)
        assertNull(event.actorName)
        assertEquals("Bỏ đi 2 hộp · Rơi vỡ", event.description())
    }

    @Test
    fun `decodes both RPC payloads`() {
        val update =
            json
                .decodeFromString<FoodMetadataUpdateDto>(
                    """{"food_id":"x","name":"Sữa chua","expiry_date":"2026-12-05",
                       "expiry_source":"USER_INPUT","ingredient_id":null,"fallback_category":"Khác",
                       "status":"ACTIVE","qty_display":2}""",
                ).toDomain(previousPrice = 45_000)
        assertEquals(LocalDate.of(2026, 12, 5), update.expiryDate)
        assertEquals(ExpirySource.USER_INPUT, update.expirySource)
        assertEquals(45_000L, update.priceVnd)

        val mutation =
            json
                .decodeFromString<StockMutationDto>(
                    """{"food_id":"x","status":"CONSUMED","qty_display":0,"qty_base":null,
                       "stock_event_id":"e","delta_value_vnd":22500}""",
                ).toDomain()
        assertEquals(FoodStatus.CONSUMED, mutation.status)
    }

    @Test
    fun `update body only carries the changed key`() {
        val expiry = SupabaseFoodRepository.updateBody("x", FoodEdit.SetExpiry(LocalDate.of(2026, 12, 5)))
        assertEquals(setOf("p_food_id", "p_expiry_date", "p_expiry_source"), expiry.keys)
        assertEquals("USER_INPUT", expiry.value("p_expiry_source"))

        assertEquals(
            setOf("p_food_id", "p_clear_expiry"),
            SupabaseFoodRepository.updateBody("x", FoodEdit.ClearExpiry).keys,
        )
        assertEquals(
            setOf("p_food_id", "p_price_vnd"),
            SupabaseFoodRepository.updateBody("x", FoodEdit.SetPrice(1)).keys,
        )
    }

    @Test
    fun `maps raised RPC codes to food errors`() {
        assertTrue(FoodErrorMapper.map("P0001", "FORBIDDEN", 400) is FoodError.Forbidden)
        assertTrue(FoodErrorMapper.map("P0001", "INSUFFICIENT_STOCK", 400) is FoodError.InsufficientStock)
        assertTrue(FoodErrorMapper.map("P0001", "FOOD_NOT_ACTIVE", 400) is FoodError.NotActive)
        assertTrue(FoodErrorMapper.map("P0001", "IDEMPOTENCY_KEY_CONFLICT", 400) is FoodError.Conflict)
        assertTrue(FoodErrorMapper.map("P0001", "PRICE_LOCKED", 400) is FoodError.PriceLocked)
        assertTrue(FoodErrorMapper.map("PGRST202", "Could not find the function", 404) is FoodError.PriceNotSupported)
        assertTrue(FoodErrorMapper.map("23514", "violates check constraint", 400) is FoodError.Validation)
        assertTrue(FoodErrorMapper.map(null, null, 401) is FoodError.Unauthorized)
    }

    @Test
    fun `decodes discard reason codes for history and banner`() {
        assertEquals("Hỏng/mốc", "SPOILED".discardReasonLabel())
        assertEquals("Rơi vỡ", "OTHER: Rơi vỡ".discardReasonLabel())
        assertNull("RECOUNT".discardReasonLabel())
    }

    private fun JsonObject.value(key: String): String = getValue(key).jsonPrimitive.content
}
