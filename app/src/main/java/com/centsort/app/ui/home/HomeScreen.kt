package com.centsort.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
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
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.ui.goals.components.GoalTopUpDialog
import com.centsort.app.ui.home.add.AddTransactionBottomSheet
import com.centsort.app.ui.home.components.BudgetStrip
import com.centsort.app.ui.home.components.DayHeader
import com.centsort.app.ui.home.components.GoalsTeaserBlock
import com.centsort.app.ui.home.components.InsightsSection
import com.centsort.app.ui.home.components.MonthSwitcher
import com.centsort.app.ui.home.components.ReceiptDetailsBottomSheet
import com.centsort.app.ui.home.components.RecurringPaymentsBlock
import com.centsort.app.ui.home.components.TransactionRow
import com.centsort.app.ui.home.components.TransferRow
import com.centsort.app.util.formatKopecks
import com.centsort.app.widget.WidgetDeepLink
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
                    style = MaterialTheme.typography.displaySmall,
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

            BudgetStrip(
                budgets = uiState.budgets,
                onClick = { onBudgetClick(uiState.yearMonth) }
            )

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    InsightsSection(insights = uiState.insights)
                }

                uiState.activeGoal?.let { goal ->
                    item {
                        GoalsTeaserBlock(
                            goal = goal,
                            onTopUp = { topUpGoal = goal },
                            onOpen = onGoalsClick
                        )
                    }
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
                                SwipeToDeleteRow(
                                    onDelete = { viewModel.onDelete(item) },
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

        FloatingActionButton(
            onClick = {
                sheetInitialType = null
                showAddSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.cd_fab_add)
            )
        }

    }

    if (showAddSheet) {
        AddTransactionBottomSheet(
            onDismiss = { showAddSheet = false },
            snackbarHostState = snackbarHostState,
            initialType = sheetInitialType,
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteRow(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState()

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        modifier = modifier,
        backgroundContent = {
            Box(
                modifier = Modifier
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
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onDelete()
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
}

@Composable
private fun filterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
)

