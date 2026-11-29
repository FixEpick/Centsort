package com.centsort.app.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedSliceId by remember { mutableStateOf<String?>(null) }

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