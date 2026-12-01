package com.centsort.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.dao.CategorySum
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.BudgetRepository
import com.centsort.app.data.repository.InsightsRepository
import com.centsort.app.data.repository.ReceiptRepository
import com.centsort.app.data.repository.RecurringPaymentRepository
import com.centsort.app.data.repository.SavingsGoalRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.data.repository.TransferRepository
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Budget
import com.centsort.app.domain.model.BudgetProgress
import com.centsort.app.domain.model.SavingsGoal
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
import com.centsort.app.util.todayEpochDay
import java.time.YearMonth
import java.util.UUID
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
    private val insightsRepository: InsightsRepository,
    private val savingsGoalRepository: SavingsGoalRepository,
    private val pendingDeleteBus: PendingDeleteBus,
    private val dataStore: SettingsDataStore
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val selectedAccountId = MutableStateFlow<String?>(null)
    private val authorFilter = MutableStateFlow<String?>(null)
    private val myAuthorName = MutableStateFlow<String?>(null)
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

    /** Последняя операция — для «повторить» по долгому нажатию на FAB. */
    val lastTransaction: StateFlow<Transaction?> = transactionRepository.observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val monthDataFlow = combine(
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

    val uiState: StateFlow<HomeUiState> = combine(
        monthDataFlow,
        selectedMonth,
        authorFilter,
        myAuthorName
    ) { data, month, filter, myName ->
        buildUiState(month, data, filter, myName)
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
        .combine(
            selectedMonth.flatMapLatest { insightsRepository.observeInsights(it) }
        ) { state, insights ->
            state.copy(insights = insights)
        }
        .combine(savingsGoalRepository.observeAll()) { state, goals ->
            val active = goals
                .filter { !it.isCompleted }
                .minWithOrNull(
                    compareBy<SavingsGoal> { it.targetEpochDay == null }
                        .thenBy { it.targetEpochDay ?: Long.MAX_VALUE }
                        .thenBy { it.createdAt }
                )
            state.copy(activeGoal = active)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            HomeUiState(
                yearMonth = YearMonth.now(),
                balanceKopecks = 0,
                days = emptyList(),
                budgets = emptyList()
            )
        )

    private fun buildUiState(
        month: YearMonth,
        data: MonthData,
        authorFilter: String?,
        myName: String?
    ): HomeUiState {
        val partnerAuthors = data.transactions
            .mapNotNull { it.authorName }
            .filter { it != myName }
            .distinct()
            .sorted()
        val filteredTransactions = when {
            authorFilter == null -> data.transactions
            authorFilter == AUTHOR_FILTER_MINE -> data.transactions.filter {
                it.authorName == null || it.authorName == myName
            }
            else -> data.transactions.filter { it.authorName == authorFilter }
        }
        val data2 = data.copy(transactions = filteredTransactions)
        val allItems = mutableListOf<HomeItem>()
        data2.transactions.forEach { allItems.add(TransactionItem(it)) }
        data2.transfers.forEach { allItems.add(TransferItem(it)) }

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

        val balance = if (data2.accountId == null) {
            data2.accounts.filter { !it.isArchived }.sumOf { it.currentBalanceKopecks }
        } else {
            data2.accounts.find { it.id == data2.accountId }?.currentBalanceKopecks ?: 0L
        }

        val sumsByCategory = data2.expenseSums.associate { it.categoryId to it.total }
        val budgets = data2.budgets.map { budget ->
            BudgetProgress(
                budget = budget,
                spentKopecks = sumsByCategory[budget.categoryId] ?: 0L
            )
        }

        val monthIncome = data2.transactions
            .filter { it.type == TransactionType.INCOME }
            .sumOf { it.amountKopecks }
        val monthExpense = data2.transactions
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountKopecks }

        return HomeUiState(
            yearMonth = month,
            balanceKopecks = balance,
            monthIncomeKopecks = monthIncome,
            monthExpenseKopecks = monthExpense,
            days = days,
            budgets = budgets,
            accounts = data2.accounts,
            selectedAccountId = data2.accountId,
            isLoading = false,
            partnerAuthors = partnerAuthors,
            myAuthorName = myName,
            selectedAuthorFilter = authorFilter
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

    fun onAuthorFilter(filter: String?) {
        authorFilter.value = filter
    }

    init {
        viewModelScope.launch {
            dataStore.familySettings.collect { s ->
                myAuthorName.value = s.authorName?.takeIf { s.enabled }
            }
        }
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

    fun topUpGoal(goalId: String, amountKopecks: Long, fromAccountId: String?) {
        viewModelScope.launch {
            savingsGoalRepository.topUp(goalId, amountKopecks, fromAccountId)
        }
    }

    fun withdrawGoal(goalId: String, amountKopecks: Long, toAccountId: String?) {
        viewModelScope.launch {
            savingsGoalRepository.withdraw(goalId, amountKopecks, toAccountId)
        }
    }

    /** Мгновенный повтор операции: копия на сегодняшнюю дату. */
    fun repeatTransaction(transaction: Transaction) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            transactionRepository.insert(
                transaction.copy(
                    id = UUID.randomUUID().toString(),
                    dateEpochDay = todayEpochDay(),
                    source = TransactionSource.MANUAL,
                    receiptId = null,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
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
        const val AUTHOR_FILTER_MINE = "__mine__"
    }
}

data class ReceiptDetailsState(
    val transaction: Transaction,
    val receipt: ReceiptEntity?,
    val lineItems: List<LineItemEntity>,
    val isLoading: Boolean
)
