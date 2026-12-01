package com.centsort.app.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.centsort.app.R
import com.centsort.app.ui.accounts.components.AccountEditDialog
import com.centsort.app.ui.accounts.components.AccountRow
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.util.formatKopecks
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    onBack: () -> Unit,
    viewModel: AccountsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val locale = Locale.getDefault()

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.accounts_title)) },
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
            FloatingActionButton(onClick = viewModel::onCreateClick) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.accounts_add)
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.accounts_total_balance, formatKopecks(uiState.totalBalanceKopecks, locale)),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.categories_show_archived),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = uiState.showArchived,
                            onCheckedChange = viewModel::onToggleArchived
                        )
                    }
                }

                if (uiState.accounts.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.DateRange,
                            title = stringResource(R.string.accounts_empty),
                            body = stringResource(R.string.empty_home_body),
                            actionLabel = stringResource(R.string.accounts_add),
                            onAction = viewModel::onCreateClick
                        )
                    }
                } else {
                    items(uiState.accounts, key = { it.id }) { account ->
                        AccountRow(
                            account = account,
                            onEdit = { viewModel.onEditClick(account) },
                            onArchive = { viewModel.onArchive(account.id) },
                            onUnarchive = { viewModel.onUnarchive(account.id) }
                        )
                    }
                }
            }
        }
    }

    uiState.dialog?.let { dialogState ->
        AccountEditDialog(
            dialog = dialogState,
            onDismiss = viewModel::onDialogDismiss,
            onSave = { name, type, initBalance, color, icon, isShared ->
                viewModel.onSave(name, type, initBalance, color, icon, isShared)
            }
        )
    }
}
