package com.centsort.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.centsort.app.data.repository.FamilySyncRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Отложенный экспорт семейного пакета в общую папку (дебаунс). */
@HiltWorker
class FamilySyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: FamilySyncRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = repository.settings.first()
        if (!settings.enabled) return Result.success()
        return repository.exportToFolder().fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() }
        )
    }

    companion object {
        const val WORK_NAME = "family_sync_export"
    }
}
