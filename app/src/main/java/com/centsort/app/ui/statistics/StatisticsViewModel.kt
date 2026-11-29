package com.centsort.app.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.ui.statistics.model.PieSlice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

private data class PeriodRange(
    val period: StatsPeriod,
    val yearMonth: YearMonth,
    val startDay: Long,
    val endDay: Long
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val txRepo: TransactionRepository,
    private val categoryRepo: CategoryRepository
) : ViewModel() {

    private val yearMonth = MutableStateFlow(YearMonth.now())
    private val period = MutableStateFlow(StatsPeriod.MONTH)

    private val periodRange = combine(period, yearMonth) { p, ym ->
        val (start, end) = when (p) {
            StatsPeriod.MONTH ->
                ym.atDay(1).toEpochDay() to ym.atEndOfMonth().toEpochDay()
            StatsPeriod.YEAR ->
                LocalDate.of(ym.year, 1, 1).toEpochDay() to
                    LocalDate.of(ym.year, 12, 31).toEpochDay()
            StatsPeriod.ALL -> 0L to Long.MAX_VALUE
        }
        PeriodRange(p, ym, start, end)
    }

    private val pieSlicesFlow = periodRange.flatMapLatest { range ->
        combine(
            txRepo.observeBetween(range.startDay, range.endDay),
            categoryRepo.observeByType(CategoryType.EXPENSE)
        ) { txs, cats ->
            val expense = txs.filter { it.type == TransactionType.EXPENSE }
            val total = expense.sumOf { it.amountKopecks }
            val catById = cats.associateBy { it.id }
            expense
                .groupBy { it.categoryId }
                .mapNotNull { (catId, list) ->
                    val cat = catById[catId] ?: return@mapNotNull null
                    val sum = list.sumOf { it.amountKopecks }
                    PieSlice(
                        categoryId = cat.id,
                        label = cat.name,
                        colorLong = cat.color,
                        amountKopecks = sum,
                        fraction = if (total > 0) sum.toFloat() / total else 0f
                    )
                }
                .sortedByDescending { it.amountKopecks }
        }
    }

    private val barGroupsFlow = periodRange.flatMapLatest { range ->
        if (range.period == StatsPeriod.ALL) {
            txRepo.observeAllBetween(range.startDay, range.endDay).map { txs ->
                txs.groupBy { LocalDate.ofEpochDay(it.dateEpochDay).year }
                    .map { (year, list) ->
                        BarGroup(
                            month = 0,
                            year = year,
                            incomeKopecks = list.filter { it.type == TransactionType.INCOME }
                                .sumOf { it.amountKopecks },
                            expenseKopecks = list.filter { it.type == TransactionType.EXPENSE }
                                .sumOf { it.amountKopecks }
                        )
                    }
                    .sortedBy { it.year }
            }
        } else {
            txRepo.observeYearlyTotalsByMonth(range.yearMonth.year).map { totals ->
                totals.map { t ->
                    BarGroup(
                        month = t.month,
                        year = null,
                        incomeKopecks = t.incomeKopecks,
                        expenseKopecks = t.expenseKopecks
                    )
                }
            }
        }
    }

    val uiState: StateFlow<StatisticsUiState> = combine(
        pieSlicesFlow,
        barGroupsFlow,
        periodRange
    ) { slices, bars, range ->
        StatisticsUiState(
            yearMonth = range.yearMonth,
            period = range.period,
            pieSlices = slices,
            barGroups = bars,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatisticsUiState())

    fun onPrevMonth() {
        yearMonth.value = yearMonth.value.minusMonths(1)
    }

    fun onNextMonth() {
        yearMonth.value = yearMonth.value.plusMonths(1)
    }

    fun onPeriodChange(newPeriod: StatsPeriod) {
        period.value = newPeriod
    }
}