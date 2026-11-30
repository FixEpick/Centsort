package com.centsort.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.centsort.app.domain.model.BackupFrequency
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager by lazy { WorkManager.getInstance(context) }

    fun schedule(frequency: BackupFrequency) {
        when (frequency) {
            BackupFrequency.OFF -> workManager.cancelUniqueWork(WORK_NAME)
            BackupFrequency.WEEKLY -> enqueuePeriodic(7)
            BackupFrequency.MONTHLY -> enqueuePeriodic(30)
        }
    }

    private fun enqueuePeriodic(days: Long) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(days, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.REPLACE,
            request
        )
    }

    fun triggerNow() {
        val request = OneTimeWorkRequestBuilder<BackupWorker>().build()
        workManager.enqueueUniqueWork(
            WORK_NAME_ONCE,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    /** Поток WorkInfo ручного бэкапа («Сделать бэкап сейчас») для статуса в UI. */
    fun observeManualBackup() =
        workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME_ONCE)

    companion object {
        private const val WORK_NAME = "auto_backup"
        private const val WORK_NAME_ONCE = "backup_now"
    }
}
