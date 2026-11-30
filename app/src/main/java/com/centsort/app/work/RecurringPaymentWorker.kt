package com.centsort.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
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
    private val notifications: RecurringNotifications
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val today = LocalDate.now().toEpochDay()
            val created = repository.processDue(today)
            if (created > 0) {
                notifications.showProcessed(created)
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
