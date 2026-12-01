package com.centsort.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateCheckResult
import com.centsort.app.update.UpdateNotifications
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Фоновая проверка обновлений (раз в 24 ч, только Wi-Fi/UNMETERED).
 * Если новая версия доступна и APK ещё не предзагружен — скачивает его
 * в cacheDir/updates/ и показывает уведомление «нажмите для установки».
 */
@HiltWorker
class AutoUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val updateManager: GitHubUpdateManager,
    private val settingsDataStore: SettingsDataStore,
    private val notifications: UpdateNotifications
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val enabled = settingsDataStore.autoDownloadUpdates.first()
        if (!enabled || !updateManager.isRepoConfigured) return Result.success()

        return when (val result = updateManager.checkForUpdates()) {
            is UpdateCheckResult.UpdateAvailable -> {
                val file = updateManager.preloadedApkFile(result.version)
                if (updateManager.isApkDownloaded(result.version)) {
                    notifications.showUpdateReady(result.version)
                    return Result.success()
                }
                val ok = updateManager.downloadApkToFile(result.apkUrl, file)
                if (ok) {
                    notifications.showUpdateReady(result.version)
                    Result.success()
                } else {
                    Result.retry()
                }
            }
            else -> Result.success()
        }
    }

    companion object {
        const val WORK_NAME = "auto_update_check"
    }
}
