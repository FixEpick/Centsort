package com.centsort.app.ui.home.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.domain.model.BudgetProgress
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.util.categoryIcon
import com.centsort.app.util.formatKopecks
import java.util.Locale
import kotlin.math.roundToInt

private val StripCardWidth = 200.dp
private val StripCardShape = RoundedCornerShape(16.dp)
private val ProgressBarHeight = 12.dp
private val ProgressBarShape = RoundedCornerShape(6.dp)

/** Пороги доли бюджета: спокойный → предупреждение → превышение. */
private const val BUDGET_WARN_RATIO = 0.75f
private const val BUDGET_ALERT_RATIO = 1.0f

/**
 * Единая горизонтальная лента «Бюджеты и цели» на главном экране.
 * Карточки бюджетов и активной цели имеют одинаковый ритм,
 * толстый прогресс-бар с анимацией и индикатор процента.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BudgetsAndGoalsStrip(
    budgets: List<BudgetProgress>,
    goal: SavingsGoal?,
    onBudgetClick: () -> Unit,
    onGoalClick: () -> Unit,
    onGoalLongClick: (SavingsGoal) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = Locale.getDefault()
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        if (budgets.isEmpty() && goal == null) {
            item {
                Card(
                    modifier = Modifier
                        .width(StripCardWidth)
                        .clickable(onClick = onBudgetClick),
                    shape = StripCardShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.budgets_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.budgets_set_limit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(budgets, key = { "budget-${it.budget.id}" }) { progress ->
                BudgetStripCard(
                    progress = progress,
                    locale = locale,
                    onClick = onBudgetClick
                )
            }
            goal?.let { g ->
                item(key = "goal-${g.id}") {
                    GoalStripCard(
                        goal = g,
                        locale = locale,
                        onClick = onGoalClick,
                        onLongClick = { onGoalLongClick(g) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetStripCard(
    progress: BudgetProgress,
    locale: Locale,
    onClick: () -> Unit
) {
    val ratio = progress.ratio
    // Прогресс заполняется с нуля при первом появлении карточки
    val progressAnim = remember { Animatable(0f) }
    LaunchedEffect(ratio) {
        progressAnim.animateTo(ratio.coerceIn(0f, 1f))
    }
    val animatedRatio = progressAnim.value
    val exceeded = ratio >= BUDGET_ALERT_RATIO
    val warning = ratio >= BUDGET_WARN_RATIO && !exceeded
    // Мягкая пульсация красной подложки при превышении лимита
    val infiniteTransition = rememberInfiniteTransition(label = "budgetAlertPulse")
    val alertAlpha by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "budgetAlertAlpha"
    )
    val progressColor = when {
        exceeded -> Color(0xFFE53935)
        warning -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.primary
    }
    val borderColor = when {
        exceeded -> Color(0xFFE53935)
        warning -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier
            .width(StripCardWidth)
            .clickable(onClick = onClick),
        shape = StripCardShape,
        border = BorderStroke(if (exceeded || warning) 1.5.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(
            containerColor = if (exceeded) {
                MaterialTheme.colorScheme.error.copy(alpha = alertAlpha)
            } else if (warning) {
                Color(0xFFF59E0B).copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = progress.budget.categoryName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.home_budget_percent, ratio.roundToInt()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = progressColor
                )
            }
            LinearProgressIndicator(
                progress = { animatedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .height(ProgressBarHeight)
                    .clip(ProgressBarShape),
                color = progressColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Text(
                text = stringResource(
                    R.string.home_budget_spent_of,
                    formatKopecks(progress.spentKopecks, locale),
                    formatKopecks(progress.budget.limitKopecks, locale)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GoalStripCard(
    goal: SavingsGoal,
    locale: Locale,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val goalAnim = remember { Animatable(0f) }
    LaunchedEffect(goal.progressFraction) {
        goalAnim.animateTo(goal.progressFraction.coerceIn(0f, 1f))
    }
    val animatedRatio = goalAnim.value
    val goalColor = Color(goal.color)
    val percent = (goal.progressFraction * 100).roundToInt()

    Card(
        modifier = Modifier
            .width(StripCardWidth)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = StripCardShape,
        border = BorderStroke(1.dp, goalColor.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(goalColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(goal.icon),
                        contentDescription = null,
                        tint = goalColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = goal.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                )
                Text(
                    text = stringResource(R.string.home_budget_percent, percent),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = goalColor
                )
            }
            LinearProgressIndicator(
                progress = { animatedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .height(ProgressBarHeight)
                    .clip(ProgressBarShape),
                color = goalColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Text(
                text = stringResource(
                    R.string.goals_saved_of,
                    formatKopecks(goal.progressKopecks, locale),
                    formatKopecks(goal.targetKopecks, locale)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
