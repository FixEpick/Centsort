package com.centsort.app.util

import java.math.BigDecimal
import java.util.Locale

private const val MAX_KOPECKS = 1_000_000_000L // 10 000 000.00 ₽

fun parseToKopecksOrNull(input: String, locale: Locale = Locale.getDefault()): Long? {
    var s = input.trim()
    if (s.isEmpty()) return null

    s = s.filter { it.isDigit() || it == ',' || it == '.' }
    if (s.lastOrNull() == ',' || s.lastOrNull() == '.') return null
    s = s.trimEnd(',', '.')
    if (s.isEmpty() || s.none { it.isDigit() }) return null

    val lastSepIndex = maxOf(s.lastIndexOf(','), s.lastIndexOf('.'))
    if (lastSepIndex >= 0) {
        s = s.mapIndexedNotNull { index, c ->
            when {
                c.isDigit() -> c.toString()
                index == lastSepIndex -> "."
                else -> null
            }
        }.joinToString("")
    } else {
        s = s.filter { it.isDigit() }
    }

    val decimal = try {
        BigDecimal(s).stripTrailingZeros()
    } catch (e: NumberFormatException) {
        return null
    }
    if (decimal.scale() > 2) return null

    val kopecks = try {
        decimal.movePointRight(2).longValueExact()
    } catch (e: ArithmeticException) {
        return null
    }
    if (kopecks <= 0 || kopecks > MAX_KOPECKS) return null
    return kopecks
}
