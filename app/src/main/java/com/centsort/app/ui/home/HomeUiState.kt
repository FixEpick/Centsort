package com.centsort.app.ui.home

import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.BudgetProgress
import com.centsort.app.domain.model.Insight
import com.centsort.app.domain.model.RecurringPayment
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.domain.model.Transfer
import com.centsort.app.domain.model.Transaction
import java.time.YearMonth

sealed interface HomeItem {
    val id: String
    val dateEpochDay: Long
    val createdAt: Long
}

data class TransactionItem(val transaction: Transaction) : HomeItem {
    override val id = transaction.id
    override val dateEpochDay = transaction.dateEpochDay
    override val createdAt = transaction.createdAt
}

data class TransferItem(val transfer: Transfer) : HomeItem {
    override val id = transfer.id
    override val dateEpochDay = transfer.dateEpochDay
    override val createdAt = transfer.createdAt
}

data class HomeUiState(
    val yearMonth: YearMonth,
    val balanceKopecks: Long,
    val monthIncomeKopecks: Long = 0L,
    val monthExpenseKopecks: Long = 0L,
    val days: List<DayGroup>,
    val budgets: List<BudgetProgress>,
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: String? = null,
    val isLoading: Boolean = true,
    val pendingDeleteIds: Set<String> = emptySet(),
    val pendingDelete: HomeItem? = null,
    val partnerAuthors: List<String> = emptyList(),
    val myAuthorName: String? = null,
    val selectedAuthorFilter: String? = null,
    val recurringPayments: List<RecurringPayment> = emptyList(),
    val insights: List<Insight> = emptyList(),
    /** Ближайшая незавершённая финансовая цель (null — блока нет). */
    val activeGoal: SavingsGoal? = null
)

data class DayGroup(
    val epochDay: Long,
    val incomeKopecks: Long,
    val expenseKopecks: Long,
    val items: List<HomeItem>
)
