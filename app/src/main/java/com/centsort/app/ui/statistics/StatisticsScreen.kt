package com.centsort.app.ui.statistics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.centsort.app.R
import com.centsort.app.ui.common.empty.EmptyState
import com.centsort.app.ui.home.components.MonthSwitcher
import com.centsort.app.ui.statistics.components.BarChart
import com.centsort.app.ui.statistics.components.BarLegend
import com.centsort.app.ui.statistics.components.PieChart
import com.centsort.app.ui.statistics.components.PieLegend
import com.centsort.app.ui.statistics.components.TrendChart
import com.centsort.app.ui.statistics.model.PieSlice
import com.centsort.app.util.formatKopecks
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedSliceId by remember { mutableStateOf<String?>(null) }

    val locale = Locale.getDefault()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.tab_statistics)) },
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatsPeriod.entries.forEachIndexed { index, p ->
                        SegmentedButton(
                            selected = uiState.period == p,
                            onClick = {
                                selectedSliceId = null
                                viewModel.onPeriodChange(p)
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = StatsPeriod.entries.size
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(
                                    when (p) {
                                        StatsPeriod.MONTH -> R.string.stats_period_month
                                        StatsPeriod.YEAR -> R.string.stats_period_year
                                        StatsPeriod.ALL -> R.string.stats_period_all
                                    }
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (uiState.period != StatsPeriod.ALL) {
                item {
                    MonthSwitcher(
                        yearMonth = uiState.yearMonth,
                        onPrevious = viewModel::onPrevMonth,
                        onNext = viewModel::onNextMonth
                    )
                }
            }

            if (uiState.partnerAuthors.isNotEmpty() || uiState.myAuthorName != null) {
                item {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 16.dp, vertical = 4.dp
                        ),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            androidx.compose.material3.FilterChip(
                                selected = uiState.selectedAuthorFilter == null,
                                onClick = { viewModel.onAuthorFilter(null) },
                                label = { Text(stringResource(R.string.author_filter_all)) }
                            )
                        }
                        if (uiState.myAuthorName != null) {
                            item {
                                androidx.compose.material3.FilterChip(
                                    selected = uiState.selectedAuthorFilter ==
                                        com.centsort.app.ui.home.HomeViewModel.AUTHOR_FILTER_MINE,
                                    onClick = {
                                        viewModel.onAuthorFilter(
                                            com.centsort.app.ui.home.HomeViewModel.AUTHOR_FILTER_MINE
                                        )
                                    },
                                    label = { Text(stringResource(R.string.author_filter_mine)) }
                                )
                            }
                        }
                        items(uiState.partnerAuthors, key = { it }) { author ->
                            androidx.compose.material3.FilterChip(
                                selected = uiState.selectedAuthorFilter == author,
                                onClick = { viewModel.onAuthorFilter(author) },
                                label = { Text(author) }
                            )
                        }
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    StatsMode.entries.forEachIndexed { index, m ->
                        SegmentedButton(
                            selected = uiState.statsMode == m,
                            onClick = {
                                selectedSliceId = null
                                viewModel.onModeChange(m)
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = StatsMode.entries.size
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(
                                    when (m) {
                                        StatsMode.EXPENSES -> R.string.stats_mode_expenses
                                        StatsMode.INCOME -> R.string.stats_mode_income
                                        StatsMode.BALANCE -> R.string.stats_mode_balance
                                    }
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(
                        when (uiState.statsMode) {
                            StatsMode.EXPENSES -> R.string.stats_expense_pie_title
                            StatsMode.INCOME -> R.string.stats_income_pie_title
                            StatsMode.BALANCE -> R.string.stats_balance_pie_title
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
            }
            if (uiState.pieSlices.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.DateRange,
                        title = stringResource(R.string.empty_statistics_title),
                        body = stringResource(
                            when (uiState.statsMode) {
                                StatsMode.EXPENSES -> R.string.stats_no_expenses
                                StatsMode.INCOME -> R.string.stats_no_income
                                StatsMode.BALANCE -> R.string.stats_no_balance
                            }
                        ),
                        compact = true
                    )
                }
            } else {
                item {
                    val (centerTitleRes, centerAmount, centerSigned) = when (uiState.statsMode) {
                        StatsMode.EXPENSES -> Triple(
                            R.string.stats_total_expenses,
                            uiState.totalExpenseKopecks,
                            false
                        )
                        StatsMode.INCOME -> Triple(
                            R.string.stats_total_income,
                            uiState.totalIncomeKopecks,
                            false
                        )
                        StatsMode.BALANCE -> Triple(
                            R.string.stats_net_balance,
                            uiState.totalIncomeKopecks - uiState.totalExpenseKopecks,
                            true
                        )
                    }
                    PieChart(
                        slices = uiState.pieSlices,
                        selectedId = selectedSliceId,
                        onSelect = { selectedSliceId = it },
                        centerTitle = stringResource(centerTitleRes),
                        centerAmountKopecks = centerAmount,
                        centerAmountSigned = centerSigned,
                        modifier = Modifier.fillMaxWidth().height(240.dp)
                    )
                }
                item {
                    PieLegend(
                        slices = uiState.pieSlices,
                        selectedId = selectedSliceId,
                        onSelect = { selectedSliceId = it }
                    )
                }
                item {
                    PeriodComparisonRow(uiState = uiState)
                }
                selectedSliceId?.let { id ->
                    uiState.pieSlices.find { it.categoryId == id }?.let { slice ->
                        item {
                            SelectedCategoryCard(
                                slice = slice,
                                stat = uiState.categoryStats[id]
                            )
                        }
                    }
                }
            }

            if (uiState.trend.any { it.amountKopecks > 0 }) {
                item {
                    Text(
                        text = stringResource(R.string.stats_trend_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                    )
                }
                item {
                    TrendChart(
                        points = uiState.trend,
                        modifier = Modifier.fillMaxWidth().height(180.dp)
                    )
                }
            }

            if (uiState.topCounterparties.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.stats_counterparties_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                    )
                }
                items(uiState.topCounterparties.size) { index ->
                    val cp = uiState.topCounterparties[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cp.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.stats_counterparty_ops,
                                    cp.count,
                                    cp.count
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatKopecks(cp.amountKopecks, locale),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.width(110.dp)
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(
                        if (uiState.period == StatsPeriod.ALL) {
                            R.string.stats_yearly_bars_title_all
                        } else {
                            R.string.stats_yearly_bars_title
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                )
            }
            if (uiState.barGroups.all { it.incomeKopecks == 0L && it.expenseKopecks == 0L }) {
                item {
                    EmptyState(
                        icon = Icons.Filled.DateRange,
                        title = stringResource(R.string.empty_statistics_title),
                        body = stringResource(R.string.stats_no_year_data),
                        compact = true
                    )
                }
            } else {
                item { BarChart(uiState.barGroups, Modifier.fillMaxWidth().height(240.dp)) }
                item { BarLegend() }
            }
        }
    }
}

private data class ComparisonItem(
    val labelRes: Int,
    val currentKopecks: Long,
    val previousKopecks: Long?,
    val goodWhenDeltaPositive: Boolean
)

@Composable
private fun PeriodComparisonRow(uiState: StatisticsUiState) {
    val locale = Locale.getDefault()
    val net = uiState.totalIncomeKopecks - uiState.totalExpenseKopecks
    val prevNet = if (uiState.previousIncomeKopecks != null &&
        uiState.previousExpenseKopecks != null
    ) {
        uiState.previousIncomeKopecks!! - uiState.previousExpenseKopecks!!
    } else {
        null
    }
    val items = listOf(
        ComparisonItem(
            R.string.stats_mode_expenses,
            uiState.totalExpenseKopecks,
            uiState.previousExpenseKopecks,
            goodWhenDeltaPositive = false
        ),
        ComparisonItem(
            R.string.stats_mode_income,
            uiState.totalIncomeKopecks,
            uiState.previousIncomeKopecks,
            goodWhenDeltaPositive = true
        ),
        ComparisonItem(
            R.string.stats_mode_balance,
            net,
            prevNet,
            goodWhenDeltaPositive = true
        )
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        items.forEach { item ->
            ComparisonCard(item = item, locale = locale, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ComparisonCard(
    item: ComparisonItem,
    locale: Locale,
    modifier: Modifier = Modifier
) {
    val prev = item.previousKopecks
    val delta = prev?.let { item.currentKopecks - it }
    val percent = if (prev != null && prev > 0 && delta != null) {
        delta * 100 / prev
    } else {
        null
    }
    val (arrow, deltaColor) = when {
        delta == null || percent == null -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
        delta > 0 -> "↑" to if (item.goodWhenDeltaPositive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.error
        }
        delta < 0 -> "↓" to if (item.goodWhenDeltaPositive) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        }
        else -> "→" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val percentText = percent?.let {
        (if (it > 0) "+" else "") + "$it%"
    } ?: ""

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = stringResource(item.labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatKopecks(item.currentKopecks, locale),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$arrow $percentText".trim(),
                style = MaterialTheme.typography.labelSmall,
                color = deltaColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SelectedCategoryCard(
    slice: PieSlice,
    stat: CategoryPeriodStat?
) {
    val locale = Locale.getDefault()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(slice.colorLong))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = slice.labelRes?.let { stringResource(it) } ?: slice.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatKopecks(slice.amountKopecks, locale),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(
                    R.string.stats_percent,
                    (slice.fraction * 100).roundToInt()
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            stat?.let { s ->
                Text(
                    text = stringResource(R.string.stats_ops_count, s.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                s.previousKopecks?.let { prev ->
                    val delta = s.currentKopecks - prev
                    val percent = if (prev > 0) delta * 100 / prev else null
                    val color = when {
                        delta > 0 -> MaterialTheme.colorScheme.error
                        delta < 0 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val arrow = when {
                        delta > 0 -> "↑"
                        delta < 0 -> "↓"
                        else -> "→"
                    }
                    val percentText = percent?.let {
                        (if (it > 0) "+" else "") + "$it%"
                    } ?: "—"
                    Text(
                        text = stringResource(R.string.stats_vs_prev_month) +
                            " $arrow $percentText",
                        style = MaterialTheme.typography.bodySmall,
                        color = color
                    )
                }
            }
        }
    }
}
