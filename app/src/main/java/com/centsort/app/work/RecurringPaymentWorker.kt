package com.centsort.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.centsort.app.data.recurring.RecurringReminderStore
import com.centsort.app.data.recurring.RecurringScheduler
import com.centsort.app.data.recurring.ReminderDedup
import com.centsort.app.data.repository.RecurringPaymentRepository
import com.centsort.app.notifications.RecurringNotifications
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate

@HiltWorker
class RecurringPaymentWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: RecurringPaymentRepository,
    private val notifications: RecurringNotifications,
    private val reminderStore: RecurringReminderStore
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val today = LocalDate.now().toEpochDay()
            val created = repository.processDue(today)
            if (created > 0) {
                notifications.showProcessed(created)
            }
            notifyUpcoming(today)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    /**
     * Напоминания за 7 дней: за 7 дней до платежа — для всех активных,
     * в день платежа — только для ручных (autoCreate = false).
     * Дедупликация по "paymentId:nextRunEpochDay" — не спамит за тот же период.
     */
    private suspend fun notifyUpcoming(todayEpochDay: Long) {
        val active = repository.getActive()
        // Чистим устаревшие ключи (удалённые платежи / сдвинутое расписание)
        reminderStore.prune(
            ReminderDedup.keysOf(active.map { it.id to it.nextRunEpochDay })
        )
        val candidates = active
            .filter {
                RecurringScheduler.needsNotification(
                    it.nextRunEpochDay, todayEpochDay, it.autoCreate
                )
            }
            .map { it.id to it.nextRunEpochDay }
        val fresh = ReminderDedup.filterNew(candidates, reminderStore.notified())
        if (fresh.isNotEmpty()) {
            reminderStore.mark(ReminderDedup.keysOf(fresh))
            notifications.showUpcoming(fresh.size)
        }
    }
}
