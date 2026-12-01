package com.centsort.app.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.domain.model.Insight
import com.centsort.app.util.formatKopecks
import java.util.Locale

/**
 * Сворачиваемые подсказки: по умолчанию видна только самая критичная,
 * остальные раскрываются кнопкой «Показать ещё (N)».
 */
@Composable
fun InsightsSection(
    insights: List<Insight>,
    modifier: Modifier = Modifier
) {
    if (insights.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()
    val visible = if (expanded) insights else insights.take(1)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.insights_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        visible.forEach { insight ->
            InsightCard(insight = insight, locale = locale)
        }
        if (insights.size > 1) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.Start)
            ) {
                Text(
                    text = if (expanded) {
                        stringResource(R.string.insights_show_less)
                    } else {
                        stringResource(R.string.insights_show_more, insights.size - 1)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun InsightCard(insight: Insight, locale: Locale) {
    val text = when (insight) {
        is Insight.BudgetForecast -> stringResource(
            R.string.insight_forecast_text,
            insight.categoryName,
            formatKopecks(insight.projectedKopecks, locale),
            formatKopecks(insight.limitKopecks, locale)
        )
        is Insight.CategorySpike -> stringResource(
            R.string.insight_spike_text,
            insight.categoryName,
            formatKopecks(insight.currentKopecks, locale),
            formatKopecks(insight.averageKopecks, locale)
        )
        is Insight.LargeExpense -> {
            val note = insight.note?.takeIf { it.isNotBlank() }
            if (note != null) {
                stringResource(
                    R.string.insight_large_text_with_note,
                    formatKopecks(insight.amountKopecks, locale),
                    note
                )
            } else {
                stringResource(
                    R.string.insight_large_text,
                    formatKopecks(insight.amountKopecks, locale)
                )
            }
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
