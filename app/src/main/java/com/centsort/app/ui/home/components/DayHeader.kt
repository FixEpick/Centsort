package com.centsort.app.ui.home.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.centsort.app.ui.home.DayGroup
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.formatKopecks
import java.util.Locale

@Composable
fun DayHeader(day: DayGroup) {
    val locale = Locale.getDefault()
    val net = day.incomeKopecks - day.expenseKopecks
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = formatEpochDay(day.epochDay, locale),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatKopecks(net, locale),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (net >= 0) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            }
        )
    }
}
