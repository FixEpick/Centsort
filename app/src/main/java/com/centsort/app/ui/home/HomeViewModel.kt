package com.centsort.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.dao.CategorySum
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.BudgetRepository
import com.centsort.app.data.repository.ReceiptRepository
import com.centsort.app.data.repository.RecurringPaymentRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.data.repository.TransferRepository
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Budget
import com.centsort.app.domain.model.BudgetProgress
import com.centsort.app.domain.model.Transfer
import com.centsort.app.domain.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val transferRepository: TransferRepository,
    private val budgetRepository: BudgetRepository,
    private val accountRepository: AccountRepository,
    private val receiptRepository: ReceiptRepository,
    private val recurringPaymentRepository: RecurringPaymentRepository,
    private val pendingDeleteBus: PendingDeleteBus
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val selectedAccountId = MutableStateFlow<String?>(null)
    private val pendingDeleteIds = MutableStateFlow<Set<String>>(emptySet())
    private val pendingDeleteItem = MutableStateFlow<HomeItem?>(null)
    private val detailsState = MutableStateFlow<ReceiptDetailsState?>(null)
    val receiptDetails: StateFlow<ReceiptDetailsState?> = detailsState
    private var deleteTimerJob: Job? = null
    private val deleteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class MonthData(
        val transactions: List<Transaction>,
        val transfers: List<Transfer>,
        val budgets: List<Budget>,
        val expenseSums: List<CategorySum>,
        val accounts: List<Account>,
        val accountId: String?
    )

    val uiState: StateFlow<HomeUiState> = combine(
        selectedMonth,
        selectedAccountId
    ) { month, accountId -> month to accountId }
        .flatMapLatest { (month, accountId) ->
            val startDay = month.atDay(1).toEpochDay()
            val endDay = month.atEndOfMonth().toEpochDay()
            combine(
                transactionRepository.observeBetween(startDay, endDay, accountId),
                transferRepository.observeBetween(startDay, endDay, accountId),
                budgetRepository.observeByMonth(month.year, month.monthValue),
                transactionRepository.observeSumByCategoryBetween(
                    TransactionType.EXPENSE, startDay, endDay, accountId
                ),
                accountRepository.observeActive()
            ) { transactions, transfers, budgets, sums, accounts ->
                MonthData(transactions, transfers, budgets, sums, accounts, accountId)
            }
        }
        .combine(selectedMonth) { data, month ->
            buildUiState(month, data)
        }
        .combine(pendingDeleteIds) { state, ids ->
            applyPendingDeleteFilter(state, ids)
        }
        .combine(pendingDeleteItem) { state, item ->
            applyPendingBalance(state, item)
        }
        .combine(recurringPaymentRepository.observeAll()) { state, recurring ->
            state.copy(recurringPayments = recurring)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            HomeUiState(YearMonth.now(), 0, emptyList(), emptyList())
        )

    private fun buildUiState(month: YearMonth, data: MonthData): HomeUiState {
        val allItems = mutableListOf<HomeItem>()
        data.transactions.forEach { allItems.add(TransactionItem(it)) }
        data.transfers.forEach { allItems.add(TransferItem(it)) }

        val days = allItems
            .groupBy { it.dateEpochDay }
            .map { (epochDay, items) ->
                val sortedItems = items.sortedByDescending { it.createdAt }
                val txs = sortedItems.filterIsInstance<TransactionItem>().map { it.transaction }
                DayGroup(
                    epochDay = epochDay,
                    incomeKopecks = txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountKopecks },
                    expenseKopecks = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountKopecks },
                    items = sortedItems
                )
            }
            .sortedByDescending { it.epochDay }

        val balance = if (data.accountId == null) {
            data.accounts.filter { !it.isArchived }.sumOf { it.currentBalanceKopecks }
        } else {
            data.accounts.find { it.id == data.accountId }?.currentBalanceKopecks ?: 0L
        }

        val sumsByCategory = data.expenseSums.associate { it.categoryId to it.total }
        val budgets = data.budgets.map { budget ->
            BudgetProgress(
                budget = budget,
                spentKopecks = sumsByCategory[budget.categoryId] ?: 0L
            )
        }

        return HomeUiState(
            yearMonth = month,
            balanceKopecks = balance,
            days = days,
            budgets = budgets,
            accounts = data.accounts,
            selectedAccountId = data.accountId,
            isLoading = false
        )
    }

    fun onPreviousMonth() {
        selectedMonth.value = selectedMonth.value.minusMonths(1)
    }

    fun onNextMonth() {
        selectedMonth.value = selectedMonth.value.plusMonths(1)
    }

    fun onSelectMonth(yearMonth: YearMonth) {
        selectedMonth.value = yearMonth
    }

    fun onAccountFilter(accountId: String?) {
        selectedAccountId.value = accountId
    }

    private fun applyPendingDeleteFilter(state: HomeUiState, ids: Set<String>): HomeUiState {
        if (ids.isEmpty()) return state.copy(pendingDeleteIds = ids)
        val days = state.days.mapNotNull { day ->
            val items = day.items.filterNot { it.id in ids }
            if (items.isEmpty()) return@mapNotNull null
            val txs = items.filterIsInstance<TransactionItem>().map { it.transaction }
            day.copy(
                incomeKopecks = txs
                    .filter { it.type == TransactionType.INCOME }
                    .sumOf { it.amountKopecks },
                expenseKopecks = txs
                    .filter { it.type == TransactionType.EXPENSE }
                    .sumOf { it.amountKopecks },
                items = items
            )
        }
        return state.copy(days = days, pendingDeleteIds = ids)
    }

    private fun applyPendingBalance(state: HomeUiState, item: HomeItem?): HomeUiState {
        if (item == null) return state.copy(pendingDelete = null)
        val delta = when (item) {
            is TransactionItem -> {
                val t = item.transaction
                val affects = state.selectedAccountId == null || t.accountId == state.selectedAccountId
                if (!affects) {
                    0L
                } else {
                    when (t.type) {
                        TransactionType.EXPENSE -> t.amountKopecks
                        TransactionType.INCOME -> -t.amountKopecks
                    }
                }
            }
            is TransferItem -> {
                val tr = item.transfer
                val filter = state.selectedAccountId
                when {
                    filter == null -> 0L
                    filter == tr.fromAccountId && filter == tr.toAccountId -> 0L
                    filter == tr.fromAccountId -> tr.amountKopecks
                    filter == tr.toAccountId -> -tr.amountKopecks
                    else -> 0L
                }
            }
        }
        return state.copy(
            balanceKopecks = state.balanceKopecks + delta,
            pendingDelete = item
        )
    }

    fun onRecurringRunNow(id: String) {
        viewModelScope.launch { recurringPaymentRepository.runNow(id) }
    }

    fun onTransactionClick(transaction: Transaction) {
        viewModelScope.launch {
            val receiptData = transaction.receiptId?.let { id ->
                receiptRepository.getReceiptWithItems(id)
            }
            detailsState.value = ReceiptDetailsState(
                transaction = transaction,
                receipt = receiptData?.first,
                lineItems = receiptData?.second ?: emptyList(),
                isLoading = false
            )
        }
    }

    fun onDetailsDismiss() {
        detailsState.value = null
    }

    fun onDelete(item: HomeItem) {
        commitPendingDelete()
        pendingDeleteIds.value = setOf(item.id)
        pendingDeleteItem.value = item
        pendingDeleteBus.show { onUndoDelete() }
        deleteTimerJob?.cancel()
        deleteTimerJob = viewModelScope.launch {
            delay(DELETE_UNDO_MILLIS)
            commitPendingDelete()
        }
    }

    fun onUndoDelete() {
        deleteTimerJob?.cancel()
        deleteTimerJob = null
        pendingDeleteIds.value = emptySet()
        pendingDeleteItem.value = null
        pendingDeleteBus.clear()
    }

    private fun commitPendingDelete() {
        val item = pendingDeleteItem.value ?: return
        deleteTimerJob?.cancel()
        deleteTimerJob = null
        pendingDeleteIds.value = emptySet()
        pendingDeleteItem.value = null
        pendingDeleteBus.clear()
        deleteScope.launch {
            runCatching {
                when (item) {
                    is TransactionItem -> transactionRepository.deleteById(item.transaction.id)
                    is TransferItem -> transferRepository.deleteById(item.transfer.id)
                }
            }.onFailure { android.util.Log.w("HomeViewModel", "delete failed", it) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        commitPendingDelete()
    }

    companion object {
        private const val DELETE_UNDO_MILLIS = 5_000L
    }
}

data class ReceiptDetailsState(
    val transaction: Transaction,
    val receipt: ReceiptEntity?,
    val lineItems: List<LineItemEntity>,
    val isLoading: Boolean
)
