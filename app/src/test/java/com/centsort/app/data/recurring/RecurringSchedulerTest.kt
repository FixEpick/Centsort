package com.centsort.app.data.recurring

import com.centsort.app.data.local.model.RecurringFrequency
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecurringSchedulerTest {

    private fun day(y: Int, m: Int, d: Int): Long = LocalDate.of(y, m, d).toEpochDay()

    @Test
    fun `daily advances by one day`() {
        assertEquals(day(2025, 1, 2), RecurringScheduler.advance(day(2025, 1, 1), RecurringFrequency.DAILY, null))
    }

    @Test
    fun `weekly advances by seven days`() {
        assertEquals(day(2025, 1, 8), RecurringScheduler.advance(day(2025, 1, 1), RecurringFrequency.WEEKLY, null))
    }

    @Test
    fun `monthly keeps day of month`() {
        assertEquals(day(2025, 2, 15), RecurringScheduler.advance(day(2025, 1, 15), RecurringFrequency.MONTHLY, 15))
    }

    @Test
    fun `monthly 31st clamps to last day of short month`() {
        // 31 января -> 28 февраля (2025 не високосный)
        assertEquals(day(2025, 2, 28), RecurringScheduler.advance(day(2025, 1, 31), RecurringFrequency.MONTHLY, 31))
        // 31 января 2024 (високосный) -> 29 февраля
        assertEquals(day(2024, 2, 29), RecurringScheduler.advance(day(2024, 1, 31), RecurringFrequency.MONTHLY, 31))
        // из февраля возвращается к 31 марта
        assertEquals(day(2025, 3, 31), RecurringScheduler.advance(day(2025, 2, 28), RecurringFrequency.MONTHLY, 31))
        // 30 апреля -> 31 мая? нет: 30 -> 31 мая (якорь 30 -> май 30)
        assertEquals(day(2025, 5, 30), RecurringScheduler.advance(day(2025, 4, 30), RecurringFrequency.MONTHLY, 30))
    }

    @Test
    fun `monthly without dayOfMonth uses day of from date`() {
        assertEquals(day(2025, 3, 10), RecurringScheduler.advance(day(2025, 2, 10), RecurringFrequency.MONTHLY, null))
    }

    @Test
    fun `yearly keeps month and day`() {
        assertEquals(day(2026, 6, 15), RecurringScheduler.advance(day(2025, 6, 15), RecurringFrequency.YEARLY, null))
    }

    @Test
    fun `yearly feb 29 clamps to feb 28 in non-leap year`() {
        assertEquals(day(2025, 2, 28), RecurringScheduler.advance(day(2024, 2, 29), RecurringFrequency.YEARLY, null))
    }

    @Test
    fun `dueDates empty when not yet time`() {
        val next = day(2025, 2, 1)
        assertEquals(emptyList<Long>(), RecurringScheduler.dueDates(next, day(2025, 1, 31), RecurringFrequency.MONTHLY, 1))
    }

    @Test
    fun `dueDates catches up missed months without duplicates`() {
        // next_run = 1 января, today = 1 апреля -> 4 платежа: янв, фев, мар, апр(1-е <= today)
        val dates = RecurringScheduler.dueDates(
            day(2025, 1, 1), day(2025, 4, 1), RecurringFrequency.MONTHLY, 1
        )
        assertEquals(
            listOf(day(2025, 1, 1), day(2025, 2, 1), day(2025, 3, 1), day(2025, 4, 1)),
            dates
        )
        // все даты уникальны
        assertEquals(dates.size, dates.toSet().size)
        // next run после догона — 1 мая
        val next = RecurringScheduler.nextAfter(dates, RecurringFrequency.MONTHLY, 1)
        assertEquals(day(2025, 5, 1), next)
    }

    @Test
    fun `dueDates single due date`() {
        val dates = RecurringScheduler.dueDates(
            day(2025, 1, 1), day(2025, 1, 1), RecurringFrequency.MONTHLY, 1
        )
        assertEquals(listOf(day(2025, 1, 1)), dates)
    }

    @Test
    fun `daily catch up over a week`() {
        val dates = RecurringScheduler.dueDates(
            day(2025, 1, 1), day(2025, 1, 7), RecurringFrequency.DAILY, null
        )
        assertEquals(7, dates.size)
        assertEquals(day(2025, 1, 1), dates.first())
        assertEquals(day(2025, 1, 7), dates.last())
    }

    // ── Окно напоминаний 0..7 дней ──────────────────────────────────

    @Test
    fun `daysUntil computes difference`() {
        val today = day(2025, 6, 1)
        assertEquals(0L, RecurringScheduler.daysUntil(today, today))
        assertEquals(7L, RecurringScheduler.daysUntil(day(2025, 6, 8), today))
        assertEquals(-3L, RecurringScheduler.daysUntil(day(2025, 5, 29), today))
    }

    @Test
    fun `inReminderWindow covers 0 to 7 days inclusive`() {
        val today = day(2025, 6, 1)
        assertEquals(false, RecurringScheduler.inReminderWindow(day(2025, 5, 31), today)) // просрочен
        assertEquals(true, RecurringScheduler.inReminderWindow(today, today))          // сегодня
        assertEquals(true, RecurringScheduler.inReminderWindow(day(2025, 6, 8), today)) // +7
        assertEquals(false, RecurringScheduler.inReminderWindow(day(2025, 6, 9), today))// +8
    }

    @Test
    fun `needsNotification at 7 days for all payments`() {
        val today = day(2025, 6, 1)
        val in7 = day(2025, 6, 8)
        assertEquals(true, RecurringScheduler.needsNotification(in7, today, autoCreate = true))
        assertEquals(true, RecurringScheduler.needsNotification(in7, today, autoCreate = false))
    }

    @Test
    fun `needsNotification on due day only for manual payments`() {
        val today = day(2025, 6, 1)
        assertEquals(false, RecurringScheduler.needsNotification(today, today, autoCreate = true))
        assertEquals(true, RecurringScheduler.needsNotification(today, today, autoCreate = false))
    }

    @Test
    fun `needsNotification false inside window and far ahead`() {
        val today = day(2025, 6, 1)
        assertEquals(false, RecurringScheduler.needsNotification(day(2025, 6, 3), today, autoCreate = false))
        assertEquals(false, RecurringScheduler.needsNotification(day(2025, 6, 20), today, autoCreate = false))
    }
}
