package com.centsort.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Фоновая проверка обновлений (раз в 24 ч, только Wi-Fi/UNMETERED).
 * Делегирует [AutoUpdateEngine]; при ошибке загрузки — retry.
 */
@HiltWorker
class AutoUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val engine: AutoUpdateEngine
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = when (engine.run()) {
        AutoUpdateResult.FAILED -> Result.retry()
        else -> Result.success()
    }

    companion object {
        const val WORK_NAME = "auto_update_check"
    }
}
