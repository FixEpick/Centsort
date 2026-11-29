package com.centsort.app.util

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Нормализует локаль: ru* → ru-RU, en* → en-US, остальное — как есть. */
private fun normalizeLocale(locale: Locale): Locale = when (locale.language) {
    "ru" -> Locale.forLanguageTag("ru-RU")
    "en" -> Locale.US
    else -> locale
}

fun formatKopecks(kopecks: Long, locale: Locale = Locale.getDefault()): String {
    val fmt = NumberFormat.getCurrencyInstance(normalizeLocale(locale))
    fmt.currency = Currency.getInstance("RUB")
    fmt.minimumFractionDigits = 2
    fmt.maximumFractionDigits = 2
    return fmt.format(BigDecimal.valueOf(kopecks).movePointLeft(2))
}
