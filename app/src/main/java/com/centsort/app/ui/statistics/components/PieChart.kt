package com.centsort.app.ui.statistics.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.ui.statistics.model.PieSlice
import com.centsort.app.util.formatKopecks
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt

private const val GAP_DEGREES = 2.5f
private const val START_ANGLE = -90f

@Composable
fun PieChart(
    slices: List<PieSlice>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    centerTitle: String,
    centerAmountKopecks: Long,
    centerAmountSigned: Boolean = false,
    modifier: Modifier = Modifier
) {
    val selected = slices.firstOrNull { it.categoryId == selectedId }

    // Угловые диапазоны сегментов (с учётом зазоров) для hit-теста
    val ranges = mutableListOf<Triple<PieSlice, Float, Float>>()
    var acc = 0f
    slices.forEach { slice ->
        val sweep = slice.fraction * 360f
        ranges.add(Triple(slice, acc, acc + sweep))
        acc += sweep
    }

    Box(modifier = modifier.fillMaxWidth().height(240.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(slices) {
                    detectTapGestures { offset ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val dx = offset.x - center.x
                        val dy = offset.y - center.y
                        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                        val maxRadius = min(size.width, size.height) / 2f - 14.dp.toPx()
                        val minRadius = maxRadius - 30.dp.toPx()
                        if (dist < minRadius || dist > maxRadius + 8.dp.toPx()) {
                            onSelect(null)
                            return@detectTapGestures
                        }
                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        angle -= START_ANGLE
                        while (angle < 0f) angle += 360f
                        while (angle >= 360f) angle -= 360f
                        val hit = ranges.firstOrNull { (_, s, e) -> angle >= s && angle < e }
                            ?.first
                        onSelect(hit?.categoryId)
                    }
                }
        ) {
            if (size.isEmpty() || slices.isEmpty()) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = min(size.width, size.height) / 2f - 14.dp.toPx()
            val strokeWidth = 32.dp.toPx()

            fun drawSlice(slice: PieSlice, startDeg: Float, radius: Float, width: Float) {
                val sweep = (slice.fraction * 360f - GAP_DEGREES * 2f).coerceAtLeast(1f)
                drawArc(
                    color = Color(slice.colorLong),
                    startAngle = START_ANGLE + startDeg + GAP_DEGREES / 2f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = width, cap = StrokeCap.Butt)
                )
            }

            if (slices.size == 1) {
                drawCircle(
                    color = Color(slices[0].colorLong),
                    radius = baseRadius,
                    center = center,
                    style = Stroke(width = strokeWidth)
                )
                return@Canvas
            }

            ranges.forEach { (slice, startDeg, _) ->
                if (slice.categoryId != selectedId) {
                    drawSlice(slice, startDeg, baseRadius, strokeWidth)
                }
            }
            // Выбранный сегмент — поверх и чуть крупнее
            ranges.firstOrNull { it.first.categoryId == selectedId }?.let { (sel, startDeg, _) ->
                drawSlice(sel, startDeg, baseRadius + 6.dp.toPx(), strokeWidth + 4.dp.toPx())
            }
        }

        if (selected != null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = selected.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Text(
                    text = stringResource(
                        R.string.stats_percent,
                        (selected.fraction * 100).roundToInt()
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formatKopecks(selected.amountKopecks),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = centerTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Text(
                    text = if (centerAmountSigned && centerAmountKopecks > 0) {
                        "+" + formatKopecks(centerAmountKopecks)
                    } else {
                        formatKopecks(centerAmountKopecks)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}
