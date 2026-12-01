package com.centsort.app.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.centsort.app.R
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.ui.goals.components.GoalEditDialog
import com.centsort.app.ui.goals.components.GoalTopUpDialog
import com.centsort.app.ui.goals.components.GoalWithdrawDialog
import com.centsort.app.util.categoryIcon
import com.centsort.app.util.formatKopecks
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    viewModel: GoalsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val locale = Locale.getDefault()

    LaunchedEffect(uiState.errorKey) {
        if (uiState.errorKey != null) {
            kotlinx.coroutines.delay(3_000)
            viewModel.onErrorConsumed()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.goals_title)) },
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
                    contentDescription = stringResource(R.string.goals_add)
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
            if (uiState.goals.isEmpty() && !uiState.isLoading) {
                EmptyState(
                    icon = Icons.Filled.DateRange,
                    title = stringResource(R.string.goals_empty_title),
                    body = stringResource(R.string.goals_empty_body),
                    actionLabel = stringResource(R.string.goals_add),
                    onAction = viewModel::onCreateClick,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.goals, key = { it.id }) { goal ->
                        GoalCard(
                            goal = goal,
                            locale = locale,
                            onClick = { viewModel.onEditClick(goal) },
                            onTopUp = { viewModel.onTopUpClick(goal) },
                            onWithdraw = { viewModel.onWithdrawClick(goal) }
                        )
                    }
                }
            }

            uiState.errorKey?.let { key ->
                Text(
                    text = stringResource(
                        if (key == "insufficient_funds") R.string.goals_insufficient_funds
                        else R.string.goals_action_failed
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                )
            }
        }
    }

    if (uiState.showCreateDialog) {
        GoalEditDialog(
            goal = null,
            accounts = uiState.accounts,
            onDismiss = viewModel::onDismissDialogs,
            onSave = { name, target, deadline, accountId, icon, color ->
                viewModel.saveGoal(null, name, target, deadline, accountId, icon, color)
            }
        )
    }

    uiState.editingGoal?.let { goal ->
        GoalEditDialog(
            goal = goal,
            accounts = uiState.accounts,
            onDismiss = viewModel::onDismissDialogs,
            onSave = { name, target, deadline, accountId, icon, color ->
                viewModel.saveGoal(goal, name, target, deadline, accountId, icon, color)
            },
            onDelete = { viewModel.deleteGoal(goal) }
        )
    }

    uiState.topUpGoal?.let { goal ->
        GoalTopUpDialog(
            goal = goal,
            accounts = uiState.accounts,
            onDismiss = viewModel::onDismissDialogs,
            onConfirm = { amount, fromAccount ->
                viewModel.topUp(goal.id, amount, fromAccount)
            }
        )
    }

    uiState.withdrawGoal?.let { goal ->
        GoalWithdrawDialog(
            goal = goal,
            accounts = uiState.accounts,
            onDismiss = viewModel::onDismissDialogs,
            onConfirm = { amount, toAccount ->
                viewModel.withdraw(goal.id, amount, toAccount)
            }
        )
    }
}

@Composable
private fun GoalCard(
    goal: SavingsGoal,
    locale: Locale,
    onClick: () -> Unit,
    onTopUp: () -> Unit,
    onWithdraw: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = categoryIcon(goal.icon),
                            contentDescription = null,
                            tint = Color(goal.color),
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = goal.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    goal.targetEpochDay?.let { day ->
                        Text(
                            text = stringResource(
                                R.string.goals_deadline_date,
                                LocalDate.ofEpochDay(day).toString()
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    goal.accountName?.let { accName ->
                        Text(
                            text = accName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (goal.isCompleted) {
                    Text(
                        text = stringResource(R.string.goals_completed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            LinearProgressIndicator(
                progress = { goal.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.goals_saved_of,
                        formatKopecks(goal.progressKopecks, locale),
                        formatKopecks(goal.targetKopecks, locale)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onTopUp) {
                    Text(
                        text = stringResource(R.string.goals_topup_confirm),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = onWithdraw,
                    enabled = goal.progressKopecks > 0
                ) {
                    Text(
                        text = stringResource(R.string.goals_withdraw_confirm),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
