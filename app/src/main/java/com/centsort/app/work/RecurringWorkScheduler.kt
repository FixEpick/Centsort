package com.centsort.app.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Периодическая (24ч) + разовая при запуске приложения обработка
 * регулярных платежей.
 */
@Singleton
class RecurringWorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager by lazy { WorkManager.getInstance(context) }

    fun ensureScheduled() {
        val periodic = PeriodicWorkRequestBuilder<RecurringPaymentWorker>(24, TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )
        // Разовый прогон при каждом запуске приложения — догоняет пропуски
        val once = OneTimeWorkRequestBuilder<RecurringPaymentWorker>().build()
        workManager.enqueueUniqueWork(
            WORK_NAME_ONCE,
            ExistingWorkPolicy.REPLACE,
            once
        )
    }

    companion object {
        private const val WORK_NAME_PERIODIC = "recurring_payments_periodic"
        private const val WORK_NAME_ONCE = "recurring_payments_now"
    }
}
