package com.centsort.app.ui.budgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.R
import com.centsort.app.ui.budgets.components.BudgetEditDialog
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.ui.budgets.components.BudgetRow
import com.centsort.app.ui.home.components.MonthSwitcher

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(
    onBack: () -> Unit,
    viewModel: BudgetsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.budgets_title)) },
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
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            MonthSwitcher(
                yearMonth = uiState.yearMonth,
                onPrevious = viewModel::onPreviousMonth,
                onNext = viewModel::onNextMonth
            )

            if (uiState.rows.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Star,
                    title = stringResource(R.string.empty_budgets_title),
                    body = stringResource(R.string.empty_budgets_body)
                )
            } else {
                val withLimit = uiState.rows.filter { it.limitKopecks != null }
                val withoutLimit = uiState.rows.filter { it.limitKopecks == null }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (withLimit.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.budgets_with_limit),
                                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(withLimit.size) { index ->
                            BudgetRow(
                                row = withLimit[index],
                                onClick = { viewModel.onEditRow(withLimit[index]) }
                            )
                        }
                    }
                    if (withoutLimit.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.budgets_without_limit),
                                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(withoutLimit.size) { index ->
                            BudgetRow(
                                row = withoutLimit[index],
                                onClick = { viewModel.onEditRow(withoutLimit[index]) }
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.dialog?.let { row ->
        BudgetEditDialog(
            row = row,
            onDismiss = viewModel::onDismissDialog,
            onSave = { limit, notify -> viewModel.onSave(row, limit, notify) },
            onDelete = { viewModel.onDelete(row) }
        )
    }
}
