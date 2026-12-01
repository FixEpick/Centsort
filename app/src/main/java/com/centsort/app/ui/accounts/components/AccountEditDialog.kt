package com.centsort.app.ui.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.domain.model.AccountType
import com.centsort.app.ui.accounts.AccountDialog
import com.centsort.app.ui.categories.components.IconAndColorPickerSection
import com.centsort.app.ui.categories.components.categoryPalette
import com.centsort.app.util.formatKopecks
import java.math.BigDecimal
import java.util.Locale

private fun parseInitialBalance(input: String): Long? {
    val s = input.trim().replace(',', '.').replace("\u00a0", "").replace(" ", "")
    if (s.isEmpty()) return 0L
    val decimal = try {
        BigDecimal(s)
    } catch (_: Exception) {
        return null
    }
    return try {
        decimal.movePointRight(2).longValueExact()
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditDialog(
    dialog: AccountDialog,
    onDismiss: () -> Unit,
    onSave: (name: String, type: AccountType, initialBalanceKopecks: Long, color: Long, icon: String, isShared: Boolean) -> Unit
) {
    val editing = (dialog as? AccountDialog.Edit)?.account
    var name by remember(dialog) { mutableStateOf(editing?.name ?: "") }
    var type by remember(dialog) { mutableStateOf(editing?.type ?: AccountType.CASH) }
    var initialBalanceInput by remember(dialog) {
        mutableStateOf(
            editing?.let {
                formatKopecks(it.initialBalanceKopecks, Locale.ROOT)
                    .replace(Regex("[^0-9,.\\-]"), "")
                    .replace(",", ".")
            } ?: "0"
        )
    }
    var icon by remember(dialog) { mutableStateOf(editing?.icon ?: "account_balance_wallet") }
    var isShared by remember(dialog) { mutableStateOf(editing?.isShared ?: true) }
    var color by remember(dialog) { mutableStateOf(editing?.color ?: categoryPalette.first()) }

    val nameBlank = name.isBlank()
    val initialBalanceKopecks = parseInitialBalance(initialBalanceInput)
    val canSave = !nameBlank && initialBalanceKopecks != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (editing == null) R.string.accounts_add
                    else R.string.accounts_edit
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.accounts_name_hint)) },
                    isError = nameBlank,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.accounts_type_label),
                    style = MaterialTheme.typography.labelLarge
                )
                val types = AccountType.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    types.forEachIndexed { index, accountType ->
                        SegmentedButton(
                            selected = type == accountType,
                            onClick = { type = accountType },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = types.size),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(
                                    when (accountType) {
                                        AccountType.CASH -> R.string.accounts_type_cash
                                        AccountType.CARD -> R.string.accounts_type_card
                                        AccountType.SAVINGS -> R.string.accounts_type_savings
                                        AccountType.OTHER -> R.string.accounts_type_other
                                    }
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = initialBalanceInput,
                    onValueChange = { initialBalanceInput = it },
                    label = { Text(stringResource(R.string.accounts_initial_balance)) },
                    isError = initialBalanceKopecks == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                IconAndColorPickerSection(
                    icon = icon,
                    color = color,
                    onIconChange = { icon = it },
                    onColorChange = { color = it }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.accounts_shared_label),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = isShared,
                        onCheckedChange = { isShared = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val kopecks = parseInitialBalance(initialBalanceInput)
                    if (kopecks != null) {
                        onSave(name, type, kopecks, color, icon, isShared)
                    }
                },
                enabled = canSave,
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
