package com.centsort.app.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.ui.home.HomeViewModel
import com.centsort.app.ui.statistics.model.PieSlice
import java.time.Month
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import com.centsort.app.domain.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

private data class PeriodStats(
    val totalExpenseKopecks: Long,
    val previousExpenseKopecks: Long?,
    val trend: List<TrendPoint>,
    val topCounterparties: List<CounterpartyTotal>
)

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
    private val categoryRepo: CategoryRepository,
    private val dataStore: SettingsDataStore
) : ViewModel() {

    private val yearMonth = MutableStateFlow(YearMonth.now())
    private val period = MutableStateFlow(StatsPeriod.MONTH)
    private val authorFilter = MutableStateFlow<String?>(null)
    private val myAuthorName = MutableStateFlow<String?>(null)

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

    private val filterContext = combine(periodRange, authorFilter, myAuthorName) { r, f, m ->
        Triple(r, f, m)
    }

    private fun authorPredicate(filter: String?, myName: String?): (Transaction) -> Boolean = when {
        filter == null -> { _ -> true }
        filter == HomeViewModel.AUTHOR_FILTER_MINE -> { tx ->
            tx.authorName == null || tx.authorName == myName
        }
        else -> { tx -> tx.authorName == filter }
    }

    private val pieSlicesFlow = filterContext.flatMapLatest { (range, filter, myName) ->
        val pred = authorPredicate(filter, myName)
        combine(
            txRepo.observeBetween(range.startDay, range.endDay).map { txs -> txs.filter(pred) },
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

    private val barGroupsFlow = filterContext.flatMapLatest { (range, filter, myName) ->
        val pred = authorPredicate(filter, myName)
        if (range.period == StatsPeriod.ALL) {
            txRepo.observeAllBetween(range.startDay, range.endDay).map { txs ->
                txs.filter(pred).groupBy { LocalDate.ofEpochDay(it.dateEpochDay).year }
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

    private val statsFlow = filterContext.flatMapLatest { (range, filter, myName) ->
        val pred = authorPredicate(filter, myName)
        val prevRange = when (range.period) {
            StatsPeriod.MONTH -> {
                val prev = range.yearMonth.minusMonths(1)
                prev.atDay(1).toEpochDay() to prev.atEndOfMonth().toEpochDay()
            }
            StatsPeriod.YEAR -> {
                val y = range.yearMonth.year - 1
                LocalDate.of(y, 1, 1).toEpochDay() to
                    LocalDate.of(y, 12, 31).toEpochDay()
            }
            StatsPeriod.ALL -> null
        }
        val current = txRepo.observeBetween(range.startDay, range.endDay)
            .map { txs -> txs.filter(pred) }
        if (prevRange == null) {
            current.map { txs -> buildStats(range, txs, null) }
        } else {
            combine(
                current,
                txRepo.observeBetween(prevRange.first, prevRange.second)
                    .map { txs -> txs.filter(pred) }
            ) { cur, prev -> buildStats(range, cur, prev) }
        }
    }

    private val authorsFlow = filterContext.flatMapLatest { (range, _, myName) ->
        txRepo.observeBetween(range.startDay, range.endDay).map { txs ->
            txs.mapNotNull { it.authorName }
                .filter { it != myName }
                .distinct()
                .sorted()
        }
    }

    private fun buildStats(
        range: PeriodRange,
        current: List<com.centsort.app.domain.model.Transaction>,
        previous: List<com.centsort.app.domain.model.Transaction>?
    ): PeriodStats {
        val expenses = current.filter { it.type == TransactionType.EXPENSE }
        val total = expenses.sumOf { it.amountKopecks }
        val prevTotal = previous
            ?.filter { it.type == TransactionType.EXPENSE }
            ?.sumOf { it.amountKopecks }

        val locale = Locale.getDefault()
        val trend = when (range.period) {
            StatsPeriod.MONTH -> {
                val byDay = expenses.groupBy { LocalDate.ofEpochDay(it.dateEpochDay).dayOfMonth }
                (1..range.yearMonth.lengthOfMonth()).map { day ->
                    TrendPoint(
                        label = day.toString(),
                        amountKopecks = byDay[day]?.sumOf { it.amountKopecks } ?: 0L
                    )
                }
            }
            StatsPeriod.YEAR -> {
                val byMonth = expenses.groupBy { LocalDate.ofEpochDay(it.dateEpochDay).monthValue }
                (1..12).map { m ->
                    TrendPoint(
                        label = Month.of(m).getDisplayName(DateTextStyle.SHORT, locale),
                        amountKopecks = byMonth[m]?.sumOf { it.amountKopecks } ?: 0L
                    )
                }
            }
            StatsPeriod.ALL -> {
                expenses.groupBy { LocalDate.ofEpochDay(it.dateEpochDay).year }
                    .toSortedMap()
                    .map { (year, list) ->
                        TrendPoint(
                            label = year.toString(),
                            amountKopecks = list.sumOf { it.amountKopecks }
                        )
                    }
            }
        }

        val counterparties = expenses
            .mapNotNull { tx ->
                val name = tx.note?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                name to tx.amountKopecks
            }
            .groupBy({ it.first }, { it.second })
            .map { (name, amounts) ->
                CounterpartyTotal(
                    name = name,
                    amountKopecks = amounts.sum(),
                    count = amounts.size
                )
            }
            .sortedByDescending { it.amountKopecks }
            .take(5)

        return PeriodStats(total, prevTotal, trend, counterparties)
    }

    private data class StatsBundle(
        val slices: List<PieSlice>,
        val bars: List<BarGroup>,
        val range: PeriodRange,
        val stats: PeriodStats,
        val partners: List<String>
    )

    private val bundleFlow = combine(
        pieSlicesFlow, barGroupsFlow, periodRange, statsFlow, authorsFlow
    ) { slices, bars, range, stats, partners ->
        StatsBundle(slices, bars, range, stats, partners)
    }

    val uiState: StateFlow<StatisticsUiState> = combine(
        bundleFlow, authorFilter, myAuthorName
    ) { b, filter, myName ->
        StatisticsUiState(
            yearMonth = b.range.yearMonth,
            period = b.range.period,
            pieSlices = b.slices,
            barGroups = b.bars,
            totalExpenseKopecks = b.stats.totalExpenseKopecks,
            previousExpenseKopecks = b.stats.previousExpenseKopecks,
            trend = b.stats.trend,
            topCounterparties = b.stats.topCounterparties,
            partnerAuthors = b.partners,
            myAuthorName = myName,
            selectedAuthorFilter = filter,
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
}
