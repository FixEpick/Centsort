package com.centsort.app.ui.goals.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.ui.categories.components.IconAndColorPickerSection
import com.centsort.app.util.formatKopecks
import com.centsort.app.util.parseToKopecksOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalEditDialog(
    goal: SavingsGoal?,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        targetKopecks: Long,
        targetEpochDay: Long?,
        accountId: String?,
        icon: String,
        color: Long
    ) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val locale = Locale.getDefault()
    var name by remember(goal) { mutableStateOf(goal?.name ?: "") }
    var targetInput by remember(goal) {
        mutableStateOf(
            goal?.targetKopecks?.let {
                formatKopecks(it, locale).replace(Regex("[^0-9,.-]"), "")
            } ?: ""
        )
    }
    var accountId by remember(goal) { mutableStateOf(goal?.accountId) }
    var targetEpochDay by remember(goal) { mutableStateOf(goal?.targetEpochDay) }
    var icon by remember(goal) { mutableStateOf(goal?.icon ?: DEFAULT_GOAL_ICON) }
    var color by remember(goal) { mutableStateOf(goal?.color ?: DEFAULT_GOAL_COLOR) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }

    val selectedAccount = accounts.firstOrNull { it.id == accountId }
    val accountLabel = selectedAccount?.name
        ?: stringResource(R.string.goals_no_account)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (goal == null) R.string.goals_create_title else R.string.goals_edit_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; showError = false },
                    label = { Text(stringResource(R.string.goals_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it; showError = false },
                    label = { Text(stringResource(R.string.goals_target_label)) },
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
                ExposedDropdownMenuBox(
                    expanded = showAccountMenu,
                    onExpandedChange = { showAccountMenu = it }
                ) {
                    OutlinedTextField(
                        value = accountLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.goals_account_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(showAccountMenu) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = showAccountMenu,
                        onDismissRequest = { showAccountMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.goals_no_account)) },
                            onClick = {
                                accountId = null
                                showAccountMenu = false
                            }
                        )
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.name) },
                                onClick = {
                                    accountId = acc.id
                                    showAccountMenu = false
                                }
                            )
                        }
                    }
                }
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
                        text = stringResource(R.string.goals_deadline_label),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showDatePicker = true }) {
                        Text(
                            targetEpochDay?.let {
                                LocalDate.ofEpochDay(it).toString()
                            } ?: stringResource(R.string.goals_deadline_none)
                        )
                    }
                    if (targetEpochDay != null) {
                        TextButton(onClick = { targetEpochDay = null }) {
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = parseToKopecksOrNull(targetInput)
                    if (name.isNotBlank() && target != null && target > 0) {
                        onSave(
                            name.trim(),
                            target,
                            targetEpochDay,
                            accountId,
                            icon,
                            color
                        )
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
                if (onDelete != null) {
                    OutlinedButton(onClick = onDelete) {
                        Text(stringResource(R.string.action_delete))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            targetEpochDay = Instant.ofEpochMilli(millis)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                                .toEpochDay()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private const val DEFAULT_GOAL_ICON = "savings"
private const val DEFAULT_GOAL_COLOR = -16776961L // 0xFF0000FF
