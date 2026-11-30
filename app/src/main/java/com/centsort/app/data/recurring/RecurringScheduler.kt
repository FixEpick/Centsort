package com.centsort.app.data.recurring

import com.centsort.app.data.local.model.RecurringFrequency
import java.time.LocalDate

/**
 * Чистая логика расписания регулярных платежей (без Android-зависимостей).
 * Все даты — epochDay (Long).
 */
object RecurringScheduler {

    /**
     * Следующая дата списания строго после [fromDay].
     * Для MONTHLY/YEARLY якорь — [dayOfMonth] (или день [fromDay], если null);
     * 31-е корректно обрезается до последнего дня короткого месяца.
     */
    fun advance(fromDay: Long, frequency: RecurringFrequency, dayOfMonth: Int?): Long {
        val from = LocalDate.ofEpochDay(fromDay)
        return when (frequency) {
            RecurringFrequency.DAILY -> from.plusDays(1).toEpochDay()
            RecurringFrequency.WEEKLY -> from.plusWeeks(1).toEpochDay()
            RecurringFrequency.MONTHLY -> nextMonthly(from, dayOfMonth).toEpochDay()
            RecurringFrequency.YEARLY -> nextYearly(from, dayOfMonth).toEpochDay()
        }
    }

    /**
     * Все даты списаний от [nextRunDay] до [today] включительно (догон пропусков).
     * Возвращает список дат в хронологическом порядке; пустой, если ещё не срок.
     * Ограничено [MAX_CATCH_UP] итерациями на случай повреждённых данных.
     */
    fun dueDates(nextRunDay: Long, today: Long, frequency: RecurringFrequency, dayOfMonth: Int?): List<Long> {
        if (nextRunDay > today) return emptyList()
        val result = mutableListOf<Long>()
        var cursor = nextRunDay
        var guard = 0
        while (cursor <= today && guard < MAX_CATCH_UP) {
            result.add(cursor)
            cursor = advance(cursor, frequency, dayOfMonth)
            guard++
        }
        return result
    }

    /** Первая дата ПОСЛЕ [today] — новый next_run после обработки всех due. */
    fun nextAfter(dueDates: List<Long>, frequency: RecurringFrequency, dayOfMonth: Int?): Long? =
        dueDates.lastOrNull()?.let { advance(it, frequency, dayOfMonth) }

    // ── Напоминания ─────────────────────────────────────────────────

    /** Окно напоминания: за 7 дней до платежа и в день платежа. */
    const val REMINDER_WINDOW_DAYS = 7L

    /** Дней до платежа (может быть отрицательным для просроченных). */
    fun daysUntil(nextRunEpochDay: Long, todayEpochDay: Long): Long =
        nextRunEpochDay - todayEpochDay

    /** Платёж попадает в окно напоминания UI (0..7 дней). */
    fun inReminderWindow(nextRunEpochDay: Long, todayEpochDay: Long): Boolean =
        daysUntil(nextRunEpochDay, todayEpochDay) in 0..REMINDER_WINDOW_DAYS

    /**
     * Нужно ли фоновое уведомление: за [REMINDER_WINDOW_DAYS] дней до платежа
     * для всех, и в день платежа — только для ручных (autoCreate = false,
     * у авто-платежей уже есть уведомление о проведении).
     */
    fun needsNotification(
        nextRunEpochDay: Long,
        todayEpochDay: Long,
        autoCreate: Boolean
    ): Boolean {
        val d = daysUntil(nextRunEpochDay, todayEpochDay)
        return d == REMINDER_WINDOW_DAYS || (d == 0L && !autoCreate)
    }

    private fun nextMonthly(from: LocalDate, dayOfMonth: Int?): LocalDate {
        val anchor = (dayOfMonth ?: from.dayOfMonth).coerceIn(1, 31)
        var candidate = from.plusMonths(1).withDayOfMonth(1)
        // идём по месяцам, пока не найдём дату строго позже from
        while (true) {
            val day = anchor.coerceAtMost(candidate.lengthOfMonth())
            val result = candidate.withDayOfMonth(day)
            if (result.isAfter(from)) return result
            candidate = candidate.plusMonths(1)
        }
    }

    private fun nextYearly(from: LocalDate, dayOfMonth: Int?): LocalDate {
        val anchorDay = (dayOfMonth ?: from.dayOfMonth).coerceIn(1, 31)
        var year = from.year + 1
        while (true) {
            val month = from.month
            val feb = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
            val maxDay = when (month) {
                java.time.Month.FEBRUARY -> if (feb) 29 else 28
                java.time.Month.APRIL, java.time.Month.JUNE,
                java.time.Month.SEPTEMBER, java.time.Month.NOVEMBER -> 30
                else -> 31
            }
            val result = LocalDate.of(year, month, minOf(anchorDay, maxDay))
            if (result.isAfter(from)) return result
            year++
        }
    }

    private const val MAX_CATCH_UP = 600
}
