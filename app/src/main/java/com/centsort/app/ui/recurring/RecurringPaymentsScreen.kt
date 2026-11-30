package com.centsort.app.ui.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.R
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.formatKopecks
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringPaymentsScreen(
    onBack: () -> Unit,
    viewModel: RecurringPaymentsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(uiState.error) {
        val err = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            context.getString(
                if (err == "invalid_input") R.string.recurring_invalid_input
                else R.string.recurring_save_failed
            )
        )
        viewModel.onErrorDismissed()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.recurring_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = viewModel::onAdd) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.recurring_add)
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            // Итоговая сумма регулярных расходов в месяц
            Card(modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.recurring_monthly_total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatKopecks(uiState.monthlyExpenseKopecks, Locale.getDefault()),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (uiState.items.isEmpty() && !uiState.isLoading) {
                Text(
                    text = stringResource(R.string.recurring_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.items, key = { it.id }) { item ->
                    RecurringItemRow(
                        item = item,
                        onToggle = { viewModel.onToggleActive(item.id, it) },
                        onRunNow = { viewModel.onRunNow(item.id) },
                        onEdit = { viewModel.onEdit(item.id) }
                    )
                }
            }
        }
    }

    if (uiState.showEditor) {
        val editing = uiState.items.firstOrNull { it.id == uiState.editingId }
        RecurringPaymentEditSheet(
            existing = editing,
            accounts = uiState.accounts,
            categoriesByType = uiState.categoriesByType,
            isSaving = uiState.isSaving,
            onDismiss = viewModel::onEditorDismiss,
            onDelete = { uiState.editingId?.let(viewModel::onDelete) },
            onSave = viewModel::save
        )
    }
}

@Composable
private fun RecurringItemRow(
    item: com.centsort.app.domain.model.RecurringPayment,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onEdit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(
                        R.string.recurring_item_meta,
                        item.categoryName,
                        item.accountName,
                        frequencyLabel(item.frequency),
                        formatEpochDay(item.nextRunEpochDay, Locale.getDefault())
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatKopecks(item.amountKopecks, Locale.getDefault()),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.type == TransactionType.EXPENSE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            TextButton(onClick = onRunNow) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.recurring_run_now),
                    modifier = Modifier.padding(end = 4.dp)
                )
                Text(
                    text = stringResource(R.string.recurring_run_now),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Switch(checked = item.isActive, onCheckedChange = onToggle)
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
