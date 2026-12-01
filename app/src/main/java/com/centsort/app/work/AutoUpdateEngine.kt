package com.centsort.app.work

import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateCheckResult
import com.centsort.app.update.UpdateNotifications
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class AutoUpdateResult { SKIPPED, READY, FAILED }

/**
 * Логика фоновой проверки и предзагрузки обновлений (выделена из
 * AutoUpdateWorker для unit-тестирования без WorkManager).
 */
@Singleton
class AutoUpdateEngine @Inject constructor(
    private val updateManager: GitHubUpdateManager,
    private val settingsDataStore: SettingsDataStore,
    private val notifications: UpdateNotifications
) {
    suspend fun run(): AutoUpdateResult {
        val enabled = settingsDataStore.autoDownloadUpdates.first()
        if (!enabled || !updateManager.isRepoConfigured) return AutoUpdateResult.SKIPPED

        return when (val result = updateManager.checkForUpdates()) {
            is UpdateCheckResult.UpdateAvailable -> {
                val file = updateManager.preloadedApkFile(result.version)
                if (updateManager.isApkDownloaded(result.version)) {
                    settingsDataStore.setCachedUpdate(result.version, file.absolutePath)
                    notifications.showUpdateReady(result.version)
                    return AutoUpdateResult.READY
                }
                val ok = updateManager.downloadApkToFile(result.apkUrl, file) { percent ->
                    notifications.showUpdateProgress(result.version, percent)
                }
                if (ok) {
                    settingsDataStore.setCachedUpdate(result.version, file.absolutePath)
                    notifications.showUpdateReady(result.version)
                    AutoUpdateResult.READY
                } else {
                    AutoUpdateResult.FAILED
                }
            }
            else -> AutoUpdateResult.SKIPPED
        }
    }
}
