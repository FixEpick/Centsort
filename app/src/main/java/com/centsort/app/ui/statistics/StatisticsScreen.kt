package com.centsort.app.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.centsort.app.util.formatKopecks
import java.time.Month
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedSliceId by remember { mutableStateOf<String?>(null) }

    val locale = Locale.getDefault()
    val comparison = remember(uiState.totalExpenseKopecks, uiState.previousExpenseKopecks, uiState.period, uiState.yearMonth) {
        val prev = uiState.previousExpenseKopecks ?: return@remember null
        val delta = uiState.totalExpenseKopecks - prev
        val percent = if (prev > 0) delta * 100 / prev else null
        val percentText = when {
            percent == null -> "—"
            percent > 0 -> "+$percent%"
            else -> "$percent%"
        }
        val periodLabel = when (uiState.period) {
            StatsPeriod.MONTH -> Month.of(uiState.yearMonth.minusMonths(1).monthValue)
                .getDisplayName(DateTextStyle.FULL, locale)
            StatsPeriod.YEAR -> (uiState.yearMonth.year - 1).toString()
            StatsPeriod.ALL -> return@remember null
        }
        percentText to periodLabel
    }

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
                Text(
                    text = stringResource(R.string.stats_expense_pie_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
            }
            if (uiState.pieSlices.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.DateRange,
                        title = stringResource(R.string.empty_statistics_title),
                        body = stringResource(R.string.stats_no_expenses),
                        compact = true
                    )
                }
            } else {
                item {
                    PieChart(
                        slices = uiState.pieSlices,
                        selectedId = selectedSliceId,
                        onSelect = { selectedSliceId = it },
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
                comparison?.let { (percentText, periodLabel) ->
                    item {
                        val delta = uiState.totalExpenseKopecks - uiState.previousExpenseKopecks!!
                        val color = when {
                            delta < 0 -> MaterialTheme.colorScheme.primary
                            delta > 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            text = stringResource(
                                R.string.stats_comparison,
                                percentText,
                                periodLabel
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = color,
                            modifier = Modifier.padding(top = 4.dp)
                        )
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
