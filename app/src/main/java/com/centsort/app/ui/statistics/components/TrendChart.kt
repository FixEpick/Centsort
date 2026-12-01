package com.centsort.app.ui.statistics.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.centsort.app.ui.statistics.TrendPoint
import com.centsort.app.ui.theme.LocalIncomeColor
import kotlin.math.max

/** Линейный график динамики расходов (дни/месяцы/годы). */
@Composable
fun TrendChart(
    points: List<TrendPoint>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val colorScheme = MaterialTheme.colorScheme
    val lineColor = LocalIncomeColor.current
    val gridColor = colorScheme.outlineVariant.copy(alpha = 0.3f)
    val labelStyle = TextStyle(
        color = colorScheme.onSurface.copy(alpha = 0.75f),
        fontSize = 10.sp
    )
    Canvas(modifier = modifier.fillMaxWidth().height(180.dp)) {
        if (size.isEmpty() || points.isEmpty()) return@Canvas
        val maxValue = maxOf(1L, points.maxOf { it.amountKopecks })
        val chartHeight = size.height * 0.82f
        val bottom = chartHeight
        val leftPad = 8.dp.toPx()
        val rightPad = 8.dp.toPx()
        val drawableWidth = size.width - leftPad - rightPad
        val step = if (points.size > 1) drawableWidth / (points.size - 1) else 0f

        // Горизонтальная сетка
        for (i in 0..3) {
            val y = bottom - (bottom * i / 3f)
            drawLine(
                color = gridColor,
                start = Offset(leftPad, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        fun pointX(index: Int) = leftPad + index * step
        fun pointY(value: Long) = bottom - (value.toFloat() / maxValue) * bottom

        val path = Path()
        points.forEachIndexed { index, point ->
            val x = pointX(index)
            val y = pointY(point.amountKopecks)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        // Заливка под линией
        val fillPath = Path().apply {
            addPath(path)
            lineTo(pointX(points.lastIndex), bottom)
            lineTo(pointX(0), bottom)
            close()
        }
        drawPath(
            fillPath,
            Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                startY = 0f,
                endY = bottom
            )
        )
        drawPath(
            path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx())
        )

        // Точки и подписи: первый, последний и максимум
        val highlight = setOf(
            0,
            points.lastIndex,
            points.indices.maxByOrNull { points[it].amountKopecks } ?: 0
        )
        points.forEachIndexed { index, point ->
            val x = pointX(index)
            val y = pointY(point.amountKopecks)
            drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))
            if (index in highlight || points.size <= 12) {
                val measured = textMeasurer.measure(point.label, labelStyle)
                drawText(
                    textMeasurer = textMeasurer,
                    text = point.label,
                    style = labelStyle,
                    topLeft = Offset(
                        (x - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width),
                        bottom + 6.dp.toPx()
                    )
                )
            }
        }
    }
}
