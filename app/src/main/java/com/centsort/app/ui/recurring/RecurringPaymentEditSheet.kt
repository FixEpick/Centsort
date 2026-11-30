package com.centsort.app.ui.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Category
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.parseToKopecksOrNull
import com.centsort.app.util.todayEpochDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringPaymentEditSheet(
    existing: com.centsort.app.domain.model.RecurringPayment?,
    accounts: List<Account>,
    categoriesByType: Map<CategoryType, List<Category>>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (RecurringPaymentInput) -> Unit
) {
    var type by remember { mutableStateOf(existing?.type ?: TransactionType.EXPENSE) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var amountInput by remember {
        mutableStateOf(
            existing?.let {
                val rubles = it.amountKopecks / 100
                val kopecks = it.amountKopecks % 100
                if (kopecks == 0L) rubles.toString() else "$rubles,$kopecks"
            } ?: ""
        )
    }
    var accountId by remember {
        mutableStateOf(existing?.accountId ?: accounts.firstOrNull()?.id ?: "")
    }
    var categoryId by remember { mutableStateOf(existing?.categoryId ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var frequency by remember {
        mutableStateOf(existing?.frequency ?: RecurringFrequency.MONTHLY)
    }
    var dayOfMonth by remember {
        mutableStateOf(
            existing?.dayOfMonth?.toString()
                ?: existing?.nextRunEpochDay?.let { LocalDate.ofEpochDay(it).dayOfMonth.toString() }
                ?: ""
        )
    }
    var nextRunDay by remember {
        mutableStateOf(existing?.nextRunEpochDay ?: todayEpochDay())
    }
    var autoCreate by remember { mutableStateOf(existing?.autoCreate ?: true) }
    var showDatePicker by remember { mutableStateOf(false) }

    val categories = categoriesByType[
        if (type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
    ].orEmpty()

    // При смене типа категория может стать невалидной — сбрасываем
    val categoryValid = categories.any { it.id == categoryId }
    val effectiveCategoryId = if (categoryValid) categoryId else ""

    val amountKopecks = parseToKopecksOrNull(amountInput)
    val canSave = title.isNotBlank() &&
        amountKopecks != null && amountKopecks > 0 &&
        accountId.isNotBlank() && effectiveCategoryId.isNotBlank() &&
        !isSaving

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(
                    if (existing == null) R.string.recurring_add
                    else R.string.recurring_edit
                ),
                style = MaterialTheme.typography.titleLarge
            )

            // Тип: расход / доход
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionTypeButton(
                    label = stringResource(R.string.recurring_type_expense),
                    selected = type == TransactionType.EXPENSE,
                    onClick = {
                        type = TransactionType.EXPENSE
                        categoryId = ""
                    },
                    modifier = Modifier.weight(1f)
                )
                TransactionTypeButton(
                    label = stringResource(R.string.recurring_type_income),
                    selected = type == TransactionType.INCOME,
                    onClick = {
                        type = TransactionType.INCOME
                        categoryId = ""
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.recurring_title_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it },
                label = { Text(stringResource(R.string.recurring_amount_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Счёт
            RecurringDropdown(
                label = stringResource(R.string.recurring_account),
                value = accounts.firstOrNull { it.id == accountId }?.name.orEmpty(),
                options = accounts.map { it.id to it.name },
                onSelect = { accountId = it }
            )

            // Категория
            RecurringDropdown(
                label = stringResource(R.string.recurring_category),
                value = categories.firstOrNull { it.id == effectiveCategoryId }?.name.orEmpty(),
                options = categories.map { it.id to it.name },
                onSelect = { categoryId = it }
            )

            // Периодичность
            RecurringDropdown(
                label = stringResource(R.string.recurring_frequency),
                value = frequencyLabel(frequency),
                options = RecurringFrequency.entries.map { it.name to frequencyLabel(it) },
                onSelect = { frequency = RecurringFrequency.valueOf(it) }
            )

            // День месяца (для MONTHLY/YEARLY)
            if (frequency == RecurringFrequency.MONTHLY || frequency == RecurringFrequency.YEARLY) {
                OutlinedTextField(
                    value = dayOfMonth,
                    onValueChange = { input ->
                        dayOfMonth = input.filter { it.isDigit() }.take(2)
                    },
                    label = { Text(stringResource(R.string.recurring_day_of_month)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Дата первого/следующего платежа
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        R.string.recurring_next_run,
                        formatEpochDay(nextRunDay, Locale.getDefault())
                    )
                )
            }

            // Автосоздание транзакции
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.recurring_auto_create),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = autoCreate, onCheckedChange = { autoCreate = it })
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.recurring_note_hint)) },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (existing != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            text = stringResource(R.string.recurring_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    Text("")
                }
                Button(
                    onClick = {
                        onSave(
                            RecurringPaymentInput(
                                title = title,
                                type = type,
                                amountKopecks = amountKopecks ?: 0L,
                                accountId = accountId,
                                categoryId = effectiveCategoryId,
                                note = note.ifBlank { null },
                                frequency = frequency,
                                dayOfMonth = dayOfMonth.toIntOrNull()
                                    ?.coerceIn(1, 31),
                                nextRunEpochDay = nextRunDay,
                                autoCreate = autoCreate
                            )
                        )
                    },
                    enabled = canSave
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    // DatePickerDialog ВНЕ ModalBottomSheet — иначе вложенный диалог
    // мгновенно закрывается вместе с шитом
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = nextRunDay
                .let { LocalDate.ofEpochDay(it) }
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            nextRunDay = Instant.ofEpochMilli(millis)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                                .toEpochDay()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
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

@Composable
private fun TransactionTypeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) {
            Text(label)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(label)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringDropdown(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun frequencyLabel(frequency: RecurringFrequency): String = stringResource(
    when (frequency) {
        RecurringFrequency.DAILY -> R.string.recurring_freq_daily
        RecurringFrequency.WEEKLY -> R.string.recurring_freq_weekly
        RecurringFrequency.MONTHLY -> R.string.recurring_freq_monthly
        RecurringFrequency.YEARLY -> R.string.recurring_freq_yearly
    }
)
