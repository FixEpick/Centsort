package com.centsort.app.ui.goals.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.util.formatKopecks
import com.centsort.app.util.parseToKopecksOrNull
import java.util.Locale

/**
 * Диалог снятия средств с финансовой цели.
 * Для цели со счётом можно выбрать счёт зачисления (создаётся Transfer);
 * «Виртуально» — уменьшение накопленной части копилки.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalWithdrawDialog(
    goal: SavingsGoal,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onConfirm: (amountKopecks: Long, toAccountId: String?) -> Unit
) {
    val locale = Locale.getDefault()
    var amountInput by remember { mutableStateOf("") }
    var toAccountId by remember { mutableStateOf<String?>(null) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }

    val destinationAccounts = accounts.filter { it.id != goal.accountId }
    val selectedAccount = destinationAccounts.firstOrNull { it.id == toAccountId }
    val accountLabel = selectedAccount?.name
        ?: stringResource(R.string.goals_topup_no_account)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goals_withdraw_title, goal.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(
                        R.string.goals_saved_of,
                        formatKopecks(goal.progressKopecks, locale),
                        formatKopecks(goal.targetKopecks, locale)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it; showError = false },
                    label = { Text(stringResource(R.string.goals_topup_amount)) },
                    isError = showError,
                    supportingText = {
                        if (showError) {
                            Text(stringResource(R.string.goals_invalid_amount))
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (goal.accountId != null && destinationAccounts.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = showAccountMenu,
                        onExpandedChange = { showAccountMenu = it }
                    ) {
                        OutlinedTextField(
                            value = accountLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.goals_withdraw_to)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(showAccountMenu)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.goals_topup_no_account)) },
                                onClick = {
                                    toAccountId = null
                                    showAccountMenu = false
                                }
                            )
                            destinationAccounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc.name) },
                                    onClick = {
                                        toAccountId = acc.id
                                        showAccountMenu = false
                                    }
                                )
                            }
                        }
                    }
                    if (toAccountId == null) {
                        Text(
                            text = stringResource(R.string.goals_withdraw_virtual_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = parseToKopecksOrNull(amountInput)
                    if (amount != null && amount > 0 && amount <= goal.progressKopecks) {
                        onConfirm(amount, toAccountId)
                    } else {
                        showError = true
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Text(stringResource(R.string.goals_withdraw_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
