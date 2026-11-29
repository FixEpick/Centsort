package com.centsort.app.ui.statistics.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.centsort.app.ui.statistics.BarGroup
import com.centsort.app.ui.theme.LocalIncomeColor
import java.time.Month
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.max

@Composable
fun BarChart(
    groups: List<BarGroup>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val colorScheme = MaterialTheme.colorScheme
    val incomeColor = LocalIncomeColor.current
    val expenseColor = colorScheme.error
    val gridColor = colorScheme.outlineVariant.copy(alpha = 0.3f)
    val labelStyle = TextStyle(
        color = colorScheme.onSurface.copy(alpha = 0.75f),
        fontSize = 11.sp
    )
    Canvas(modifier = modifier.fillMaxWidth().height(240.dp)) {
        if (size.isEmpty() || groups.isEmpty()) return@Canvas
        val maxValue = maxOf(
            1L,
            groups.maxOfOrNull { maxOf(it.incomeKopecks, it.expenseKopecks) } ?: 0L
        )
        val chartHeight = size.height * 0.88f
        val bottom = chartHeight
        val groupWidth = size.width / groups.size
        val barWidth = groupWidth * 0.3f
        val gap = groupWidth * 0.05f
        val cornerRadius = 6.dp.toPx()
        val locale = Locale.getDefault()

        // Горизонтальная сетка
        for (i in 0..3) {
            val y = bottom - (bottom * i / 3f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        fun drawBar(x: Float, value: Long, brush: Brush) {
            val h = (value.toFloat() / maxValue) * bottom
            if (h <= 0f) return
            val top = bottom - h
            val r = cornerRadius.coerceAtMost(h / 2f)
            // Скругляем только верхние углы: path с дугами
            val path = Path().apply {
                moveTo(x, bottom)
                lineTo(x, top + r)
                arcTo(
                    rect = Rect(x, top, x + 2 * r, top + 2 * r),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false
                )
                lineTo(x + barWidth - 2 * r, top)
                arcTo(
                    rect = Rect(x + barWidth - 2 * r, top, x + barWidth, top + 2 * r),
                    startAngleDegrees = 270f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false
                )
                lineTo(x + barWidth, bottom)
                close()
            }
            drawPath(path, brush)
        }

        groups.forEachIndexed { index, group ->
            val groupX = index * groupWidth + groupWidth / 2f
            val incomeX = groupX - barWidth - gap / 2f
            val expenseX = groupX + gap / 2f

            drawBar(
                incomeX,
                group.incomeKopecks,
                Brush.verticalGradient(
                    listOf(incomeColor, incomeColor.copy(alpha = 0.65f))
                )
            )
            drawBar(
                expenseX,
                group.expenseKopecks,
                Brush.verticalGradient(
                    listOf(expenseColor, expenseColor.copy(alpha = 0.65f))
                )
            )

            val label = group.year?.toString()
                ?: Month.of(group.month).getDisplayName(DateTextStyle.SHORT, locale)
            val measured = textMeasurer.measure(label, labelStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = label,
                style = labelStyle,
                topLeft = Offset(
                    groupX - measured.size.width / 2f,
                    bottom + 6.dp.toPx()
                )
            )
        }
    }
}