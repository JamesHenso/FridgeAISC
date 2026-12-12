package com.fridgewise.app.feature.inventory.data

import com.fridgewise.app.feature.inventory.domain.FoodError

/**
 * Maps PostgREST/RPC failures to [FoodError] (contract §5.5). `RAISE EXCEPTION '<CODE>'` arrives as
 * `code = P0001`, `message = <CODE>`. Kept free of SDK types so it is unit-testable.
 */
internal object FoodErrorMapper {
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_FORBIDDEN = 403

    /** PostgREST: no function matches the given arguments (server without `p_price_vnd`). */
    const val FUNCTION_NOT_FOUND = "PGRST202"

    fun map(
        code: String?,
        message: String?,
        statusCode: Int?,
    ): FoodError {
        val raised = message?.trim().orEmpty()
        return when {
            raised == "UNAUTHORIZED" || statusCode == HTTP_UNAUTHORIZED || code == "PGRST301" -> {
                FoodError
                    .Unauthorized()
            }

            raised == "FORBIDDEN" || code == "42501" || statusCode == HTTP_FORBIDDEN -> {
                FoodError.Forbidden()
            }

            raised == "FOOD_NOT_FOUND" -> {
                FoodError.NotFound()
            }

            raised == "FOOD_NOT_ACTIVE" || raised == "CANNOT_ADJUST_DISCARDED_LOT" -> {
                FoodError.NotActive()
            }

            raised == "INSUFFICIENT_STOCK" -> {
                FoodError.InsufficientStock()
            }

            raised == "IDEMPOTENCY_KEY_CONFLICT" -> {
                FoodError.Conflict()
            }

            raised == "PRICE_LOCKED" -> {
                FoodError.PriceLocked()
            }

            code == FUNCTION_NOT_FOUND -> {
                FoodError.PriceNotSupported()
            }

            raised in VALIDATION_CODES || code == "23514" || code == "22P02" -> {
                FoodError.Validation()
            }

            else -> {
                FoodError.Unknown()
            }
        }
    }

    private val VALIDATION_CODES =
        setOf(
            "INVALID_STOCK_ACTION",
            "INVALID_DELTA_QUANTITY",
            "IDEMPOTENCY_KEY_REQUIRED",
            "INVALID_PRICE",
        )
}
