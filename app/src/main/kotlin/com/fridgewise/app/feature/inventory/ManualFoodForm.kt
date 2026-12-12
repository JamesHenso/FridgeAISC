package com.fridgewise.app.feature.inventory

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.validation.FoodFieldResult
import com.fridgewise.app.domain.validation.FoodInputValidation
import com.fridgewise.app.feature.inventory.domain.ManualFood

internal data class ManualFoodForm(
    val fridge: Fridge,
    val name: String = "",
    val quantity: String = "",
    val unit: String = "",
    val expiryDate: String = "",
    val price: String = "",
    val showErrors: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val requiresSignIn: Boolean = false,
) {
    val validName: Boolean
        get() = name.trim().isNotEmpty() && name.trim().none(Char::isISOControl)
    val parsedQuantity
        get() =
            quantity
                .trim()
                .takeIf(quantityPattern::matches)
                ?.replace(',', '.')
                ?.toBigDecimalOrNull()
                ?.takeIf { it.signum() > 0 }
    val unitResult
        get() = FoodInputValidation.unit(unit)
    val dateResult
        get() = FoodInputValidation.date(expiryDate, allowVietnameseFormat = true)
    val priceResult
        get() = FoodInputValidation.price(price)

    fun toPayload(): ManualFood? {
        val quantity = parsedQuantity ?: return null
        val validatedUnit = (unitResult as? FoodFieldResult.Valid)?.value ?: return null
        val date = dateResult as? FoodFieldResult.Valid ?: return null
        val price = priceResult as? FoodFieldResult.Valid ?: return null
        if (!validName) return null
        return ManualFood(name.trim(), quantity.stripTrailingZeros(), validatedUnit, date.value, price.value)
    }

    private companion object {
        val quantityPattern = Regex("[0-9]{1,10}(?:[.,][0-9]{1,4})?")
    }
}

internal enum class ManualFoodField {
    NAME,
    QUANTITY,
    UNIT,
    EXPIRY_DATE,
    PRICE,
}
