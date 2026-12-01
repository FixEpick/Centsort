package com.centsort.app.ui.statistics

import com.centsort.app.ui.statistics.model.PieSlice
import java.time.YearMonth

enum class StatsPeriod { MONTH, YEAR, ALL }

/** Режим диаграммы: структура расходов, источники доходов или баланс. */
enum class StatsMode { EXPENSES, INCOME, BALANCE }

/** Синтетические id секторов режима «Баланс». */
const val BALANCE_INCOME_SLICE_ID = "__balance_income"
const val BALANCE_EXPENSE_SLICE_ID = "__balance_expense"
const val BALANCE_INCOME_COLOR = 0xFF43A047L
const val BALANCE_EXPENSE_COLOR = 0xFFE53935L

/** Статистика категории за период и за предыдущий период. */
data class CategoryPeriodStat(
    val currentKopecks: Long,
    val previousKopecks: Long?,
    val count: Int
)

/** Группа столбцов: либо месяц года (year == null), либо целый год (month == 0). */
data class BarGroup(
    val month: Int,
    val year: Int?,
    val incomeKopecks: Long,
    val expenseKopecks: Long
)

/** Точка графика динамики расходов (день/месяц/год). */
data class TrendPoint(
    val label: String,
    val amountKopecks: Long
)

/** Контрагент (заметка) с суммой и количеством расходов. */
data class CounterpartyTotal(
    val name: String,
    val amountKopecks: Long,
    val count: Int
)

data class StatisticsUiState(
    val yearMonth: YearMonth = YearMonth.now(),
    val period: StatsPeriod = StatsPeriod.MONTH,
    val pieSlices: List<PieSlice> = emptyList(),
    val barGroups: List<BarGroup> = emptyList(),
    val totalExpenseKopecks: Long = 0L,
    val previousExpenseKopecks: Long? = null,
    val totalIncomeKopecks: Long = 0L,
    val previousIncomeKopecks: Long? = null,
    val statsMode: StatsMode = StatsMode.EXPENSES,
    val categoryStats: Map<String, CategoryPeriodStat> = emptyMap(),
    val trend: List<TrendPoint> = emptyList(),
    val topCounterparties: List<CounterpartyTotal> = emptyList(),
    val partnerAuthors: List<String> = emptyList(),
    val myAuthorName: String? = null,
    val selectedAuthorFilter: String? = null,
    val isLoading: Boolean = true
)
