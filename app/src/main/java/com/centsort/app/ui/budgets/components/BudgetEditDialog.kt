package com.centsort.app.ui.budgets.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.ui.budgets.BudgetRowUi
import com.centsort.app.util.formatKopecks
import java.util.Locale

private const val MAX_LIMIT_KOPECKS = 10_000_000_000L

@Composable
fun BudgetEditDialog(
    row: BudgetRowUi,
    onDismiss: () -> Unit,
    onSave: (limitInput: String, notifyOnExceed: Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val locale = Locale.getDefault()
    var limitInput by remember(row) {
        mutableStateOf(
            row.limitKopecks?.let { formatKopecks(it, locale).replace(Regex("[^0-9,.-]"), "") } ?: ""
        )
    }
    var notifyOnExceed by remember(row) { mutableStateOf(row.notifyOnExceed) }
    var showError by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    fun parsedLimit(): Long? {
        val parsed = com.centsort.app.util.parseToKopecksOrNull(limitInput) ?: return null
        return parsed.takeIf { it > 0 && it <= MAX_LIMIT_KOPECKS }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.category.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = {
                        limitInput = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.budgets_limit_label)) },
                    isError = showError,
                    supportingText = {
                        if (showError) {
                            Text(stringResource(R.string.budgets_invalid_amount))
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.budgets_notify_exceed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = notifyOnExceed,
                        onCheckedChange = { notifyOnExceed = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (parsedLimit() != null) {
                        onSave(limitInput, notifyOnExceed)
                    } else {
                        showError = true
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (row.limitKopecks != null) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDelete()
                        }
                    ) {
                        Text(stringResource(R.string.budgets_delete))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}
