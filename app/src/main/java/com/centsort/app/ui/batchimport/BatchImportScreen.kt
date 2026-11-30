package com.centsort.app.ui.batchimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.R
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.formatKopecks
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchImportScreen(
    onDone: () -> Unit,
    onCancel: () -> Unit,
    viewModel: BatchImportViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(uiState.savedCount) {
        if (uiState.savedCount > 0) onDone()
    }
    LaunchedEffect(uiState.error) {
        val err = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            context.getString(
                if (err == "category_create_failed") R.string.draft_save_failed
                else R.string.batch_import_empty
            )
        )
        viewModel.onErrorDismissed()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.batch_import_title)) },
                navigationIcon = {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    viewModel.onSelectAll(
                        uiState.items.any { !it.selected }
                    )
                }) {
                    Text(
                        stringResource(
                            if (uiState.items.all { it.selected }) R.string.batch_import_deselect_all
                            else R.string.batch_import_select_all
                        )
                    )
                }
                Button(
                    onClick = viewModel::save,
                    enabled = uiState.selectedCount > 0 && !uiState.isSaving
                ) {
                    Text(
                        stringResource(
                            R.string.batch_import_add_selected,
                            uiState.selectedCount
                        )
                    )
                }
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
            // Выбор счёта
            AccountSelector(
                accounts = uiState.accounts,
                selectedId = uiState.selectedAccountId,
                onSelect = viewModel::onAccountChange
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(uiState.items) { index, item ->
                    BatchItemRow(
                        item = item,
                        categories = uiState.categoriesByType[
                            if (item.operation.type == TransactionType.EXPENSE) {
                                CategoryType.EXPENSE
                            } else {
                                CategoryType.INCOME
                            }
                        ].orEmpty(),
                        onToggle = { viewModel.onToggle(index) },
                        onMerchantChange = { viewModel.onMerchantChange(index, it) },
                        onCategoryChange = { viewModel.onCategoryChange(index, it) },
                        onCreateCategory = { viewModel.createCategoryForItem(index) },
                        onCreateNamedCategory = {
                            viewModel.createNamedCategoryForItem(index, it)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSelector(
    accounts: List<com.centsort.app.domain.model.Account>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = accounts.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        OutlinedTextField(
            value = selected?.name ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.batch_import_account)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(account.name) },
                    onClick = {
                        onSelect(account.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchItemRow(
    item: BatchItem,
    categories: List<com.centsort.app.domain.model.Category>,
    onToggle: () -> Unit,
    onMerchantChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onCreateCategory: () -> Unit,
    onCreateNamedCategory: (String) -> Unit
) {
    var catExpanded by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var showMerchantDialog by remember { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == item.categoryId }
    val op = item.operation

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = item.selected, onCheckedChange = { onToggle() })
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.displayMerchant
                                ?: stringResource(R.string.batch_import_unknown_merchant),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(onClick = { showMerchantDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.batch_import_edit_merchant),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            R.string.batch_import_item_meta,
                            formatEpochDay(op.dateEpochDay, Locale.getDefault()),
                            op.bankCategory ?: ""
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatKopecks(op.amountKopecks, Locale.getDefault()),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (op.type == TransactionType.EXPENSE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            if (item.isDuplicate) {
                AssistChip(
                    onClick = {},
                    label = { Text(stringResource(R.string.batch_import_duplicate)) },
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            // Категория + чип создания
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = catExpanded,
                    onExpandedChange = { catExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedCategory?.name
                            ?: stringResource(R.string.batch_import_choose_category),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = catExpanded,
                        onDismissRequest = { catExpanded = false }
                    ) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = {
                                    onCategoryChange(cat.id)
                                    catExpanded = false
                                }
                            )
                        }
                    }
                }
                item.suggestedNewCategoryName?.let { name ->
                    AssistChip(
                        onClick = onCreateCategory,
                        label = {
                            Text(stringResource(R.string.draft_category_create_format, name))
                        },
                        leadingIcon = {
                            Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                        },
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                AssistChip(
                    onClick = { showNewCategoryDialog = true },
                    label = { Text(stringResource(R.string.add_category)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.add_category)
                        )
                    },
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }

    if (showMerchantDialog) {
        MerchantEditDialog(
            initialName = item.displayMerchant.orEmpty(),
            onDismiss = { showMerchantDialog = false },
            onConfirm = { name ->
                onMerchantChange(name)
                showMerchantDialog = false
            }
        )
    }

    if (showNewCategoryDialog) {
        com.centsort.app.ui.categories.components.NewCategoryDialog(
            existingNamesLower = categories.map { it.name.lowercase() }.toSet(),
            onDismiss = { showNewCategoryDialog = false },
            onConfirm = { name ->
                onCreateNamedCategory(name)
                showNewCategoryDialog = false
            }
        )
    }
}

@Composable
private fun MerchantEditDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    val trimmed = name.trim()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_import_edit_merchant)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.batch_import_merchant_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty()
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
