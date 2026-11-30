package com.centsort.app.ui.categories.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Контрастная палитра категорий (30 цветов = 6 рядов по 5) — хорошо различима
 * на круговой диаграмме в светлой и тёмной темах.
 */
val categoryPalette: List<Long> = listOf(
    // Тёплые
    0xFFE53935, // красный
    0xFFFF8A65, // коралловый
    0xFFFB8C00, // оранжевый
    0xFFF9A825, // янтарный
    0xFFFDD835, // жёлтый
    0xFFD4AF37, // золотой
    // Зелёные
    0xFF9CCC65, // лаймовый
    0xFF43A047, // изумрудный
    0xFF2E7D32, // хвойный зелёный
    0xFF9E9D24, // оливковый
    0xFF80CBC4, // мятный
    // Холодные сине-зелёные
    0xFF26A69A, // бирюзовый
    0xFF00ACC1, // циан
    0xFF29B6F6, // небесно-голубой
    0xFF1E88E5, // синий
    0xFF1565C0, // кобальтовый
    0xFF3949AB, // индиго
    0xFF3D5AFE, // ультрамарин
    // Фиолетово-розовые
    0xFF8E24AA, // фиолетовый
    0xFF6A1B9A, // сливовый
    0xFFB39DDB, // лавандовый
    0xFFC2185B, // пурпурный
    0xFFEC407A, // фуксия
    0xFFFF80AB, // розовый
    // Тёмные и нейтральные
    0xFF800020, // бордовый
    0xFFB85C38, // терракотовый
    0xFFB87333, // медный
    0xFF795548, // коричневый
    0xFF455A64, // графитово-синий
    0xFF90A4AE  // стальной
)

/**
 * Подбирает цвет для новой категории: сначала свободный из палитры,
 * иначе — наименее используемый среди [usedColors].
 */
fun pickUnusedCategoryColor(usedColors: Collection<Long>): Long {
    val counts = usedColors.groupingBy { it }.eachCount()
    return categoryPalette.firstOrNull { it !in counts }
        ?: categoryPalette.minByOrNull { counts[it] ?: 0 }
        ?: 0xFF5C6BC0
}

@Composable
fun ColorPicker(
    selectedColor: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    // Ровно 5 кружков в ряд — 30 цветов = 6 рядов
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        categoryPalette.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { color ->
                    ColorSwatch(color, selectedColor, onSelect, Modifier.weight(1f))
                }
                repeat(5 - row.size) { Box(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    color: Long,
    selectedColor: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSelected = color == selectedColor
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(color))
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable { onSelect(color) }
    )
}
