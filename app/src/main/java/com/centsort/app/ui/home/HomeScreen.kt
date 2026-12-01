package com.centsort.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.R
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.domain.model.Transaction
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.ui.goals.components.GoalTopUpDialog
import com.centsort.app.ui.goals.components.GoalWithdrawDialog
import com.centsort.app.ui.home.add.AddTransactionBottomSheet
import com.centsort.app.ui.home.components.BudgetsAndGoalsStrip
import com.centsort.app.ui.home.components.DayHeader
import com.centsort.app.ui.home.components.InsightsSection
import com.centsort.app.ui.home.components.MonthSwitcher
import com.centsort.app.ui.home.components.ReceiptDetailsBottomSheet
import com.centsort.app.ui.home.components.RecurringPaymentsBlock
import com.centsort.app.ui.home.components.TransactionRow
import com.centsort.app.ui.home.components.TransferRow
import com.centsort.app.ui.theme.LocalIncomeColor
import com.centsort.app.util.formatKopecks
import com.centsort.app.widget.WidgetDeepLink
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    snackbarHostState: SnackbarHostState,
    onBudgetClick: (java.time.YearMonth) -> Unit,
    onScanClick: () -> Unit,
    onTransferClick: () -> Unit,
    onRecurringClick: () -> Unit,
    onGoalsClick: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val detailsState by viewModel.receiptDetails.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var sheetInitialType by remember { mutableStateOf<TransactionType?>(null) }
    var topUpGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var withdrawGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var goalActionsFor by remember { mutableStateOf<SavingsGoal?>(null) }
    var repeatCandidate by remember { mutableStateOf<Transaction?>(null) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var fabMenuExpanded by remember { mutableStateOf(false) }
    val lastTransaction by viewModel.lastTransaction.collectAsState()

    LaunchedEffect(Unit) {
        for (type in WidgetDeepLink.channel) {
            sheetInitialType = type
            showAddSheet = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            MonthSwitcher(
                yearMonth = uiState.yearMonth,
                onPrevious = viewModel::onPreviousMonth,
                onNext = viewModel::onNextMonth
            )

            AnimatedContent(
                targetState = uiState.balanceKopecks,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "balanceAmount"
            ) { balance ->
                Text(
                    text = formatKopecks(balance, Locale.getDefault()),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            Text(
                text = stringResource(R.string.home_balance_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.home_month_income,
                        formatKopecks(uiState.monthIncomeKopecks, Locale.getDefault())
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalIncomeColor.current
                )
                Text(
                    text = stringResource(
                        R.string.home_month_expense,
                        formatKopecks(uiState.monthExpenseKopecks, Locale.getDefault())
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            RecurringPaymentsBlock(
                payments = uiState.recurringPayments,
                onRunNow = viewModel::onRecurringRunNow,
                onOpenAll = onRecurringClick
            )

            // Account Filter Chips
            if (uiState.accounts.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = uiState.selectedAccountId == null,
                            onClick = { viewModel.onAccountFilter(null) },
                            label = { Text(stringResource(R.string.home_filter_all_accounts)) },
                            colors = filterChipColors()
                        )
                    }
                    items(uiState.accounts, key = { it.id }) { account ->
                        FilterChip(
                            selected = uiState.selectedAccountId == account.id,
                            onClick = { viewModel.onAccountFilter(account.id) },
                            label = { Text(account.name) },
                            colors = filterChipColors()
                        )
                    }
                }
            }

            // Author Filter Chips (семейный бюджет)
            if (uiState.partnerAuthors.isNotEmpty() || uiState.myAuthorName != null) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = uiState.selectedAuthorFilter == null,
                            onClick = { viewModel.onAuthorFilter(null) },
                            label = { Text(stringResource(R.string.author_filter_all)) },
                            colors = filterChipColors()
                        )
                    }
                    if (uiState.myAuthorName != null) {
                        item {
                            FilterChip(
                                selected = uiState.selectedAuthorFilter == HomeViewModel.AUTHOR_FILTER_MINE,
                                onClick = { viewModel.onAuthorFilter(HomeViewModel.AUTHOR_FILTER_MINE) },
                                label = { Text(stringResource(R.string.author_filter_mine)) },
                                colors = filterChipColors()
                            )
                        }
                    }
                    items(uiState.partnerAuthors, key = { it }) { author ->
                        FilterChip(
                            selected = uiState.selectedAuthorFilter == author,
                            onClick = { viewModel.onAuthorFilter(author) },
                            label = { Text(author) },
                            colors = filterChipColors()
                        )
                    }
                }
            }

            BudgetsAndGoalsStrip(
                budgets = uiState.budgets,
                goal = uiState.activeGoal,
                onBudgetClick = { onBudgetClick(uiState.yearMonth) },
                onGoalClick = onGoalsClick,
                onGoalLongClick = { goalActionsFor = it }
            )

            Crossfade(
                targetState = uiState.selectedAccountId,
                label = "accountContentFade",
                modifier = Modifier.fillMaxSize()
            ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    InsightsSection(insights = uiState.insights)
                }

                if (uiState.days.isEmpty() && !uiState.isLoading) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.DateRange,
                            title = stringResource(R.string.empty_home_title),
                            body = stringResource(R.string.empty_home_body),
                            actionLabel = stringResource(R.string.empty_home_action),
                            onAction = {
                                sheetInitialType = null
                                showAddSheet = true
                            },
                            modifier = Modifier.fillParentMaxSize()
                        )
                    }
                } else {
                    items(uiState.days, key = { it.epochDay }) { day ->
                        Column {
                            DayHeader(day = day)
                            day.items.forEach { item ->
                                SwipeActionRow(
                                    onDelete = { viewModel.onDelete(item) },
                                    onEdit = (item as? TransactionItem)?.let {
                                        {
                                            editingTransaction = it.transaction
                                            sheetInitialType = null
                                            showAddSheet = true
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    when (item) {
                                        is TransactionItem -> TransactionRow(
                                            transaction = item.transaction,
                                            onClick = { viewModel.onTransactionClick(item.transaction) }
                                        )
                                        is TransferItem -> TransferRow(transfer = item.transfer)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        val haptic = LocalHapticFeedback.current
        Box {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .size(56.dp)
                .combinedClickable(
                    onClick = {
                        editingTransaction = null
                        sheetInitialType = null
                        showAddSheet = true
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        fabMenuExpanded = true
                    }
                ),
            shape = FloatingActionButtonDefaults.shape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_fab_add)
                )
            }
        }
        DropdownMenu(
            expanded = fabMenuExpanded,
            onDismissRequest = { fabMenuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_type_expense)) },
                onClick = {
                    fabMenuExpanded = false
                    editingTransaction = null
                    sheetInitialType = TransactionType.EXPENSE
                    showAddSheet = true
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_type_income)) },
                onClick = {
                    fabMenuExpanded = false
                    editingTransaction = null
                    sheetInitialType = TransactionType.INCOME
                    showAddSheet = true
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transfer_button)) },
                onClick = {
                    fabMenuExpanded = false
                    onTransferClick()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_scan_receipt)) },
                onClick = {
                    fabMenuExpanded = false
                    onScanClick()
                }
            )
            lastTransaction?.let { last ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_repeat)) },
                    onClick = {
                        fabMenuExpanded = false
                        repeatCandidate = last
                    }
                )
            }
        }
        }

    }

    if (showAddSheet) {
        AddTransactionBottomSheet(
            onDismiss = {
                showAddSheet = false
                editingTransaction = null
            },
            snackbarHostState = snackbarHostState,
            initialType = sheetInitialType,
            editingTransaction = editingTransaction,
            onScanClick = {
                showAddSheet = false
                onScanClick()
            },
            onTransferClick = {
                showAddSheet = false
                onTransferClick()
            }
        )
    }

    detailsState?.let { state ->
        ReceiptDetailsBottomSheet(
            state = state,
            onDismiss = viewModel::onDetailsDismiss
        )
    }

    topUpGoal?.let { goal ->
        GoalTopUpDialog(
            goal = goal,
            accounts = uiState.accounts,
            onDismiss = { topUpGoal = null },
            onConfirm = { amount, fromAccount ->
                viewModel.topUpGoal(goal.id, amount, fromAccount)
                topUpGoal = null
            }
        )
    }

    withdrawGoal?.let { goal ->
        GoalWithdrawDialog(
            goal = goal,
            accounts = uiState.accounts,
            onDismiss = { withdrawGoal = null },
            onConfirm = { amount, toAccount ->
                viewModel.withdrawGoal(goal.id, amount, toAccount)
                withdrawGoal = null
            }
        )
    }

    repeatCandidate?.let { tx ->
        AlertDialog(
            onDismissRequest = { repeatCandidate = null },
            title = { Text(stringResource(R.string.repeat_last_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.repeat_last_body,
                        tx.categoryName,
                        formatKopecks(tx.amountKopecks, Locale.getDefault())
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.repeatTransaction(tx)
                    repeatCandidate = null
                }) {
                    Text(stringResource(R.string.action_repeat))
                }
            },
            dismissButton = {
                TextButton(onClick = { repeatCandidate = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    goalActionsFor?.let { goal ->
        AlertDialog(
            onDismissRequest = { goalActionsFor = null },
            title = { Text(stringResource(R.string.goal_quick_actions)) },
            text = { Text(goal.name) },
            confirmButton = {
                TextButton(onClick = {
                    goalActionsFor = null
                    topUpGoal = goal
                }) {
                    Text(stringResource(R.string.goals_topup_confirm))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        goalActionsFor = null
                        withdrawGoal = goal
                    }) {
                        Text(stringResource(R.string.goals_withdraw_confirm))
                    }
                    TextButton(onClick = { goalActionsFor = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionRow(
    onDelete: () -> Unit,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState()

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = onEdit != null,
        modifier = modifier,
        backgroundContent = {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = stringResource(R.string.action_edit),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = stringResource(R.string.snackbar_deleted),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        },
        content = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                content()
            }
        }
    )

    val haptic = LocalHapticFeedback.current
    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onDelete()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.StartToEnd -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onEdit?.invoke()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            else -> Unit
        }
    }
}

@Composable
private fun filterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
)

