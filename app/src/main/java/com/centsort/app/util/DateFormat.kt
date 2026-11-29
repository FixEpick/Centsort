package com.centsort.app.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

fun formatEpochDay(epochDay: Long, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(locale)
        .format(LocalDate.ofEpochDay(epochDay))

fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

fun formatEpochMillis(epochMilli: Long, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .format(java.time.Instant.ofEpochMilli(epochMilli).atZone(java.time.ZoneId.systemDefault()))
