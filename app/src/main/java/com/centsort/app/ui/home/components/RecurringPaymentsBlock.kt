package com.centsort.app.ui.home.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.recurring.RecurringScheduler
import com.centsort.app.domain.model.RecurringPayment
import com.centsort.app.util.categoryIcon
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.formatKopecks
import com.centsort.app.util.todayEpochDay
import java.util.Locale

/**
 * Компактный блок регулярных платежей на главном экране.
 * - Есть платежи в окне 0–7 дней → карточка-напоминание со списком и кнопкой «Провести».
 * - Все платежи дальше 7 дней → сводная строка с ближайшим платежом.
 * - Нет активных платежей → блок не отображается.
 */
@Composable
fun RecurringPaymentsBlock(
    payments: List<RecurringPayment>,
    onRunNow: (String) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = todayEpochDay()
    val active = payments.filter { it.isActive }
    if (active.isEmpty()) return

    val upcoming = active
        .filter { RecurringScheduler.inReminderWindow(it.nextRunEpochDay, today) }
        .sortedBy { it.nextRunEpochDay }

    if (upcoming.isNotEmpty()) {
        ReminderCard(upcoming, today, onRunNow, onOpenAll, modifier)
    } else {
        val nearest = active.minByOrNull { it.nextRunEpochDay } ?: return
        SummaryCard(nearest, onOpenAll, modifier)
    }
}

@Composable
private fun ReminderCard(
    upcoming: List<RecurringPayment>,
    today: Long,
    onRunNow: (String) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.recurring_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenAll) {
                    Text(
                        text = stringResource(R.string.recurring_block_view_all),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            upcoming.forEach { payment ->
                ReminderRow(
                    payment = payment,
                    daysUntil = RecurringScheduler.daysUntil(payment.nextRunEpochDay, today),
                    onRunNow = { onRunNow(payment.id) }
                )
            }
        }
    }
}

@Composable
private fun ReminderRow(
    payment: RecurringPayment,
    daysUntil: Long,
    onRunNow: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Цветная иконка категории
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(payment.categoryColor)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = categoryIcon(payment.categoryIcon),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(modifier = Modifier
            .weight(1f)
            .padding(horizontal = 10.dp)) {
            Text(
                text = payment.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatKopecks(payment.amountKopecks, Locale.getDefault()),
                style = MaterialTheme.typography.bodySmall,
                color = if (payment.type == TransactionType.EXPENSE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }

        // Бейдж срока
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = dueBadgeText(daysUntil),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        // «Провести» или бейдж «Авто»
        if (payment.autoCreate) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.recurring_auto_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else {
            TextButton(onClick = onRunNow, modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    text = stringResource(R.string.recurring_run_now_short),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun dueBadgeText(daysUntil: Long): String = when (daysUntil) {
    0L -> stringResource(R.string.recurring_today)
    1L -> stringResource(R.string.recurring_tomorrow)
    else -> pluralStringResource(R.plurals.recurring_days_left, daysUntil.toInt(), daysUntil)
}

@Composable
private fun SummaryCard(
    nearest: RecurringPayment,
    onOpenAll: () -> Unit,
    modifier: Modifier
) {
    Card(
        onClick = onOpenAll,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(nearest.categoryColor)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(nearest.categoryIcon),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)) {
                Text(
                    text = stringResource(R.string.recurring_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${nearest.title} • ${formatEpochDay(nearest.nextRunEpochDay, Locale.getDefault())}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatKopecks(nearest.amountKopecks, Locale.getDefault()),
                style = MaterialTheme.typography.titleSmall,
                color = if (nearest.type == TransactionType.EXPENSE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
    }
}
