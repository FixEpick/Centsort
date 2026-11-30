package com.centsort.app.ui.categories

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.ui.categories.components.CategoryEditDialog
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.ui.categories.components.CategoryRow
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onOpenBudgets: (YearMonth) -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentMonth = YearMonth.now()

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.tab_categories)) },
                actions = {
                    IconButton(onClick = { onOpenBudgets(currentMonth) }) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.budgets_title)
                        )
                    }
                    IconButton(onClick = viewModel::onCreateClick) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.categories_add)
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val selectedIndex = if (uiState.type == CategoryType.EXPENSE) 0 else 1
            TabRow(selectedTabIndex = selectedIndex) {
                Tab(
                    selected = selectedIndex == 0,
                    onClick = { viewModel.onTabChange(CategoryType.EXPENSE) },
                    text = { Text(stringResource(R.string.categories_tab_expense)) }
                )
                Tab(
                    selected = selectedIndex == 1,
                    onClick = { viewModel.onTabChange(CategoryType.INCOME) },
                    text = { Text(stringResource(R.string.categories_tab_income)) }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Checkbox(
                    checked = uiState.showArchived,
                    onCheckedChange = viewModel::onToggleArchived
                )
                Text(
                    text = stringResource(R.string.categories_show_archived),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (uiState.categories.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.List,
                    title = stringResource(R.string.empty_categories_title),
                    body = stringResource(R.string.empty_categories_body),
                    actionLabel = stringResource(R.string.empty_categories_action),
                    onAction = viewModel::onCreateClick
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(
                        uiState.categories,
                        key = { _, c -> c.id }
                    ) { index, category ->
                        CategoryRow(
                            category = category,
                            index = index,
                            totalCount = uiState.categories.size,
                            onEdit = { viewModel.onEditClick(category) },
                            onArchive = { viewModel.onArchive(category.id) },
                            onUnarchive = { viewModel.onUnarchive(category.id) },
                            onMoveUp = { viewModel.onMoveUp(index) },
                            onMoveDown = { viewModel.onMoveDown(index) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    uiState.dialog?.let { dialog ->
        CategoryEditDialog(
            dialog = dialog,
            duplicateError = uiState.errorRes == R.string.categories_duplicate,
            onDismiss = viewModel::onDialogDismiss,
            onSave = viewModel::onSave,
            usedColors = uiState.categories.map { it.color }
        )
    }
}
