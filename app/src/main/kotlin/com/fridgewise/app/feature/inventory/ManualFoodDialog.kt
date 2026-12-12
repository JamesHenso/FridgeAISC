package com.fridgewise.app.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.fridgewise.app.R
import com.fridgewise.app.domain.validation.FoodFieldResult
import com.fridgewise.app.ui.components.FoodDateField
import com.fridgewise.app.ui.components.FoodPriceField
import com.fridgewise.app.ui.components.FoodUnitField

@Composable
internal fun ManualFoodDialog(
    form: ManualFoodForm,
    onChange: (ManualFoodField, String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onSignInAgain: () -> Unit,
) {
    val editable = !form.isSaving && !form.requiresSignIn
    val fieldModifier = Modifier.fillMaxWidth()
    val invalidName = form.showErrors && !form.validName
    val invalidQuantity = form.showErrors && form.parsedQuantity == null

    AlertDialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnBackPress = !form.isSaving, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.manual_food_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(form.fridge.name)
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { onChange(ManualFoodField.NAME, it) },
                    modifier = fieldModifier,
                    enabled = editable,
                    label = { Text(stringResource(R.string.manual_food_name)) },
                    singleLine = true,
                    isError = invalidName,
                    supportingText =
                        if (invalidName) {
                            { Text(stringResource(R.string.manual_food_name_invalid)) }
                        } else {
                            null
                        },
                )
                OutlinedTextField(
                    value = form.quantity,
                    onValueChange = { onChange(ManualFoodField.QUANTITY, it) },
                    modifier = fieldModifier,
                    enabled = editable,
                    label = { Text(stringResource(R.string.manual_food_quantity)) },
                    singleLine = true,
                    isError = invalidQuantity,
                    supportingText =
                        if (invalidQuantity) {
                            { Text(stringResource(R.string.manual_food_quantity_invalid)) }
                        } else {
                            null
                        },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                FoodUnitField(
                    value = form.unit,
                    onValueChange = { onChange(ManualFoodField.UNIT, it) },
                    modifier = fieldModifier,
                    error = if (form.showErrors) (form.unitResult as? FoodFieldResult.Invalid)?.error else null,
                    enabled = editable,
                )
                FoodDateField(
                    value = form.expiryDate,
                    onValueChange = { onChange(ManualFoodField.EXPIRY_DATE, it) },
                    modifier = fieldModifier,
                    error = if (form.showErrors) (form.dateResult as? FoodFieldResult.Invalid)?.error else null,
                    enabled = editable,
                )
                FoodPriceField(
                    value = form.price,
                    onValueChange = { onChange(ManualFoodField.PRICE, it) },
                    modifier = fieldModifier,
                    error = if (form.showErrors) (form.priceResult as? FoodFieldResult.Invalid)?.error else null,
                    enabled = editable,
                )
                form.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (form.requiresSignIn) {
                Button(onClick = onSignInAgain) { Text(stringResource(R.string.sign_in_again_food)) }
            } else {
                Button(onClick = onSave, enabled = editable) {
                    Text(stringResource(if (form.isSaving) R.string.manual_food_saving else R.string.manual_food_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = !form.isSaving) {
                Text(stringResource(R.string.manual_food_cancel))
            }
        },
    )
}
