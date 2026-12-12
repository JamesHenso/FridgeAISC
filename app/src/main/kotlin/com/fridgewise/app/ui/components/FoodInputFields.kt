package com.fridgewise.app.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.fridgewise.app.R
import com.fridgewise.app.domain.validation.FoodFieldError

@Composable
fun FoodUnitField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: FoodFieldError? = null,
    enabled: Boolean = true,
) {
    FoodTextField(value, onValueChange, modifier, stringResource(R.string.food_unit), error, enabled)
}

@Composable
fun FoodDateField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: FoodFieldError? = null,
    enabled: Boolean = true,
    label: String = stringResource(R.string.food_expiry_date),
) {
    FoodTextField(value, onValueChange, modifier, label, error, enabled)
}

@Composable
fun FoodPriceField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: FoodFieldError? = null,
    enabled: Boolean = true,
    supportingText: String? = null,
) {
    FoodTextField(
        value,
        onValueChange,
        modifier,
        stringResource(R.string.food_price),
        error,
        enabled,
        keyboardType = KeyboardType.Number,
        supportingText = supportingText,
    )
}

@Composable
private fun FoodTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    label: String,
    error: FoodFieldError?,
    enabled: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    supportingText: String? = null,
) {
    val hint = if (error != null) stringResource(error.messageId) else supportingText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = hint?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

private val FoodFieldError.messageId: Int
    get() =
        when (this) {
            FoodFieldError.REQUIRED -> R.string.food_field_required
            FoodFieldError.INVALID_UNIT -> R.string.food_unit_invalid
            FoodFieldError.INVALID_DATE -> R.string.food_date_invalid
            FoodFieldError.INVALID_PRICE -> R.string.food_price_invalid
            FoodFieldError.PRICE_OUT_OF_RANGE -> R.string.food_price_out_of_range
        }
