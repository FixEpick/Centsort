package com.centsort.app.ui.receipt.draft

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.R
import com.centsort.app.domain.model.LineItemDraft
import com.centsort.app.ui.receipt.draft.components.DraftCategorySelector
import com.centsort.app.ui.receipt.draft.components.DraftField
import com.centsort.app.ui.receipt.draft.components.LineItemEditDialog
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.formatKopecks
import java.util.Locale
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import com.centsort.app.data.local.model.RecurringFrequency
import java.time.LocalDate
import java.time.ZoneOffset
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftReceiptScreen(
    receiptId: String,
    onSaved: () -> Unit,
    onCancel: () -> Unit,
    viewModel: DraftReceiptViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<LineItemDraft?>(null) }
    var showItemDialog by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    BackHandler { viewModel.discard() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                DraftEvent.Saved -> onSaved()
                DraftEvent.Cancelled -> onCancel()
            }
        }
    }

    LaunchedEffect(uiState.error) {
        val error = uiState.error ?: return@LaunchedEffect
        val message = when (error) {
            "load_failed" -> context.getString(R.string.draft_save_failed)
            else -> context.getString(R.string.draft_save_failed)
        }
        snackbarHostState.showSnackbar(message)
        viewModel.onErrorDismissed()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.draft_title)) },
                navigationIcon = {
                    IconButton(onClick = { viewModel.discard() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_cancel)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.discard() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                        )
                        viewModel.save()
                    },
                    enabled = uiState.canSave && !uiState.isLoading,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.draft_save))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            uiState.sellerName?.let { seller ->
                DraftField(label = stringResource(R.string.draft_seller_label)) {
                    Text(
                        text = seller,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            val uncertain = uiState.isOcrSource
            DraftField(label = stringResource(R.string.draft_total_label)) {
                Column {
                    OutlinedTextField(
                        value = uiState.totalInput,
                        onValueChange = viewModel::onTotalChange,
                        singleLine = true,
                        isError = uiState.totalInput.isNotBlank() && uiState.totalKopecks == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (uncertain) Modifier.background(
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                    RoundedCornerShape(4.dp)
                                ) else Modifier
                            )
                    )
                    if (uncertain) {
                        Text(
                            text = stringResource(R.string.draft_check_data_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            DraftField(label = stringResource(R.string.draft_date_label)) {
                Column {
                    OutlinedButton(onClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        showDatePicker = true
                    }) {
                        Text(formatEpochDay(uiState.dateEpochDay, Locale.getDefault()))
                    }
                    if (uncertain) {
                        Text(
                            text = stringResource(R.string.draft_check_data_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            DraftField(
                label = stringResource(R.string.draft_category_label),
                required = true
            ) {
                if (uiState.categories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.draft_category_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    DraftCategorySelector(
                        categories = uiState.categories,
                        selectedId = uiState.categoryId,
                        onSelect = viewModel::onCategoryChange
                    )
                }
                uiState.suggestedNewCategoryName?.let { name ->
                    androidx.compose.material3.AssistChip(
                        onClick = viewModel::createSuggestedCategory,
                        label = {
                            Text(
                                stringResource(
                                    R.string.draft_category_create_format,
                                    name
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                AssistChip(
                    onClick = { showCategoryDialog = true },
                    label = {
                        Text(stringResource(R.string.add_category))
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.add_category)
                        )
                    },
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            DraftField(label = stringResource(R.string.draft_note_label)) {
                OutlinedTextField(
                    value = uiState.note,
                    onValueChange = viewModel::onNoteChange,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            DraftField(label = stringResource(R.string.draft_repeat_regularly)) {
                Column {
                    Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.draft_repeat_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = uiState.repeatRegularly,
                            onCheckedChange = viewModel::onRepeatToggle
                        )
                    }
                    if (uiState.repeatRegularly) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            RecurringFrequency.entries.forEach { freq ->
                                val label = stringResource(
                                    when (freq) {
                                        RecurringFrequency.DAILY -> R.string.recurring_freq_daily
                                        RecurringFrequency.WEEKLY -> R.string.recurring_freq_weekly
                                        RecurringFrequency.MONTHLY -> R.string.recurring_freq_monthly
                                        RecurringFrequency.YEARLY -> R.string.recurring_freq_yearly
                                    }
                                )
                                FilterChip(
                                    selected = uiState.repeatFrequency == freq,
                                    onClick = { viewModel.onRepeatFrequencyChange(freq) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }

            DraftField(
                label = stringResource(R.string.draft_items_title),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Column {
                    if (uiState.lineItems.isEmpty()) {
                        Text(
                            text = stringResource(R.string.draft_items_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.lineItems.forEach { item ->
                            Row(
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingItem = item
                                        showItemDialog = true
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.draft_item_summary,
                                            BigDecimal(item.quantityX1000).movePointLeft(3)
                                                .stripTrailingZeros().toPlainString(),
                                            formatKopecks(item.totalKopecks, Locale.getDefault())
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.onDeleteLineItem(item.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.draft_item_delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            editingItem = null
                            showItemDialog = true
                        },
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        Text(stringResource(R.string.draft_item_add))
                    }
                }
            }
        }
    }

    if (showItemDialog) {
        LineItemEditDialog(
            initial = editingItem,
            onDismiss = { showItemDialog = false },
            onSave = { item ->
                if (editingItem == null) {
                    viewModel.onAddLineItem(item)
                } else {
                    viewModel.onUpdateLineItem(item)
                }
                showItemDialog = false
            }
        )
    }

    if (showCategoryDialog) {
        com.centsort.app.ui.categories.components.NewCategoryDialog(
            existingNamesLower = uiState.categories
                .map { it.name.lowercase() }
                .toSet(),
            onDismiss = { showCategoryDialog = false },
            onConfirm = { name ->
                viewModel.createCategory(name)
                showCategoryDialog = false
            }
        )
    }

    if (showDatePicker) {
        val initialMillis = LocalDate.ofEpochDay(uiState.dateEpochDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        viewModel.onDateChange(millis / 86_400_000L)
                    }
                    showDatePicker = false
                }) {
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
