package com.centsort.app.ui.statistics

import com.centsort.app.ui.statistics.model.PieSlice
import java.time.YearMonth

enum class StatsPeriod { MONTH, YEAR, ALL }

/** Группа столбцов: либо месяц года (year == null), либо целый год (month == 0). */
data class BarGroup(
    val month: Int,
    val year: Int?,
    val incomeKopecks: Long,
    val expenseKopecks: Long
)

data class StatisticsUiState(
    val yearMonth: YearMonth = YearMonth.now(),
    val period: StatsPeriod = StatsPeriod.MONTH,
    val pieSlices: List<PieSlice> = emptyList(),
    val barGroups: List<BarGroup> = emptyList(),
    val isLoading: Boolean = true
)