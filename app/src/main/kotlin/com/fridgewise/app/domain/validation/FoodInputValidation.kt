package com.fridgewise.app.domain.validation

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

sealed interface FoodFieldResult<out T> {
    data class Valid<T>(
        val value: T,
    ) : FoodFieldResult<T>

    data class Invalid(
        val error: FoodFieldError,
    ) : FoodFieldResult<Nothing>
}

enum class FoodFieldError {
    REQUIRED,
    INVALID_UNIT,
    INVALID_DATE,
    INVALID_PRICE,
    PRICE_OUT_OF_RANGE,
}

object FoodInputValidation {
    private val isoDate = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    private val vietnameseDate = Regex("[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}")
    private val vietnameseFormatter =
        DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
    private val plainPrice = Regex("[0-9]+")
    private val groupedPrice = Regex("""[0-9]{1,3}([. ])[0-9]{3}(?:\1[0-9]{3})*+""")
    private val currencySuffix = Regex("""\s*(?:VND|VNĐ|₫|đ)$""", RegexOption.IGNORE_CASE)
    private val standardUnits = setOf("kg", "g", "gr", "ml", "lít", "pcs")

    fun unit(
        raw: String,
        required: Boolean = true,
    ): FoodFieldResult<String?> {
        val text = raw.trim()
        if (text.isEmpty()) return empty(required)
        if (text.any(Char::isISOControl)) return FoodFieldResult.Invalid(FoodFieldError.INVALID_UNIT)
        val lower = text.lowercase(Locale.ROOT)
        return FoodFieldResult.Valid(
            when {
                lower == "lit" -> "lít"
                lower in standardUnits -> lower
                else -> text
            },
        )
    }

    fun date(
        raw: String,
        required: Boolean = false,
        allowVietnameseFormat: Boolean = false,
    ): FoodFieldResult<LocalDate?> {
        val text = raw.trim()
        if (text.isEmpty()) return empty(required)
        val formatter =
            when {
                isoDate.matches(text) -> DateTimeFormatter.ISO_LOCAL_DATE
                allowVietnameseFormat && vietnameseDate.matches(text) -> vietnameseFormatter
                else -> return FoodFieldResult.Invalid(FoodFieldError.INVALID_DATE)
            }
        val date =
            try {
                LocalDate.parse(text, formatter)
            } catch (_: DateTimeParseException) {
                return FoodFieldResult.Invalid(FoodFieldError.INVALID_DATE)
            }
        if (date.year == 0) return FoodFieldResult.Invalid(FoodFieldError.INVALID_DATE)
        return FoodFieldResult.Valid(date)
    }

    fun price(
        raw: String,
        required: Boolean = false,
    ): FoodFieldResult<Long?> {
        val text = raw.trim()
        if (text.isEmpty()) return empty(required)
        val amount =
            text
                .replace(currencySuffix, "")
                .trim()
                .replace('\u00a0', ' ')
                .replace('\u202f', ' ')
        if (!plainPrice.matches(amount) && !groupedPrice.matches(amount)) {
            return FoodFieldResult.Invalid(FoodFieldError.INVALID_PRICE)
        }
        val value =
            amount.replace(".", "").replace(" ", "").toLongOrNull()
                ?: return FoodFieldResult.Invalid(FoodFieldError.PRICE_OUT_OF_RANGE)
        return FoodFieldResult.Valid(value)
    }

    private fun empty(required: Boolean): FoodFieldResult<Nothing?> =
        if (required) FoodFieldResult.Invalid(FoodFieldError.REQUIRED) else FoodFieldResult.Valid(null)
}
