package com.centsort.app.ui.receipt.draft.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.domain.model.LineItemDraft
import com.centsort.app.util.formatKopecks
import com.centsort.app.util.parseToKopecksOrNull
import java.math.BigDecimal
import java.util.Locale
import java.util.UUID

/**
 * Диалог добавления/редактирования позиции чека.
 * quantity — в штуках ("1.5" → quantityX1000 = 1500), price — цена за единицу.
 */
@Composable
fun LineItemEditDialog(
    initial: LineItemDraft?,
    onDismiss: () -> Unit,
    onSave: (LineItemDraft) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var quantity by remember {
        mutableStateOf(
            initial?.let {
                BigDecimal(it.quantityX1000).movePointLeft(3).stripTrailingZeros().toPlainString()
            } ?: "1"
        )
    }
    var price by remember {
        mutableStateOf(
            initial?.let {
                BigDecimal(it.priceKopecks).movePointLeft(2).stripTrailingZeros().toPlainString()
            } ?: ""
        )
    }

    val quantityX1000: Long? = remember(quantity) {
        quantity.toBigDecimalOrNull()?.let {
            runCatching { it.movePointRight(3).longValueExact() }.getOrNull()
        }
    }
    val priceKopecks = remember(price) { parseToKopecksOrNull(price) }
    val totalKopecks = if (quantityX1000 != null && priceKopecks != null && quantityX1000 > 0) {
        priceKopecks * quantityX1000 / 1000L
    } else {
        null
    }
    val valid = name.isNotBlank() && quantityX1000 != null && quantityX1000 > 0 &&
        priceKopecks != null && priceKopecks > 0 && totalKopecks != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.draft_item_add else R.string.draft_item_edit
                )
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.draft_item_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text(stringResource(R.string.draft_item_qty)) },
                    singleLine = true,
                    isError = quantity.isNotBlank() && quantityX1000 == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text(stringResource(R.string.draft_item_price)) },
                    singleLine = true,
                    isError = price.isNotBlank() && priceKopecks == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                totalKopecks?.let {
                    Text(
                        text = stringResource(
                            R.string.draft_item_total,
                            formatKopecks(it, Locale.getDefault())
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (valid) {
                        onSave(
                            LineItemDraft(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                name = name.trim(),
                                quantityX1000 = quantityX1000!!,
                                priceKopecks = priceKopecks!!,
                                totalKopecks = totalKopecks!!,
                                sortOrder = initial?.sortOrder ?: 0
                            )
                        )
                    }
                },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
