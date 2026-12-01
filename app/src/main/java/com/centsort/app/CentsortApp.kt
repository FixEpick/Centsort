package com.centsort.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.seed.DebugSeed
import com.centsort.app.data.local.seed.DefaultDataSeed
import com.centsort.app.notifications.BackupNotifications
import com.centsort.app.notifications.BudgetNotifications
import com.centsort.app.notifications.RecurringNotifications
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateBus
import com.centsort.app.update.UpdateCheckResult
import com.centsort.app.update.UpdateNotifications
import com.centsort.app.widget.WidgetUpdater
import com.centsort.app.work.AutoUpdateScheduler
import com.centsort.app.work.RecurringWorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CentsortApp : Application(), Configuration.Provider {

    @Inject
    lateinit var centsortDatabase: CentsortDatabase

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var backupNotifications: BackupNotifications

    @Inject
    lateinit var budgetNotifications: BudgetNotifications

    @Inject
    lateinit var recurringNotifications: RecurringNotifications

    @Inject
    lateinit var recurringWorkScheduler: RecurringWorkScheduler

    @Inject
    lateinit var widgetUpdater: WidgetUpdater

    @Inject
    lateinit var updateManager: GitHubUpdateManager

    @Inject
    lateinit var updateBus: UpdateBus

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var updateNotifications: UpdateNotifications

    @Inject
    lateinit var autoUpdateScheduler: AutoUpdateScheduler

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    private suspend fun silentUpdateCheck() {
        if (!updateManager.isRepoConfigured) return
        val lastCheck = settingsDataStore.getLastUpdateCheckAt() ?: 0L
        val now = System.currentTimeMillis()
        if (now - lastCheck < UPDATE_CHECK_INTERVAL_MS) return
        settingsDataStore.setLastUpdateCheckAt(now)
        when (val result = updateManager.checkForUpdates()) {
            is UpdateCheckResult.UpdateAvailable -> updateBus.show(
                UpdateBus.AvailableUpdate(
                    version = result.version,
                    changelog = result.changelog,
                    apkUrl = result.apkUrl
                )
            )
            else -> Unit
        }
    }

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    }

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            android.os.StrictMode.setVmPolicy(
                android.os.StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .penaltyLog()
                    .build()
            )
        }
        backupNotifications.ensureChannel()
        budgetNotifications.ensureChannel()
        recurringNotifications.ensureChannel()
        updateNotifications.ensureChannel()
        recurringWorkScheduler.ensureScheduled()
        autoUpdateScheduler.ensureScheduled()
        widgetUpdater.start()
        applicationScope.launch {
            runCatching { DefaultDataSeed.seedIfEmpty(centsortDatabase) }
                .onFailure { Log.w("CentsortSeed", "default seed failed", it) }
        }
        applicationScope.launch { silentUpdateCheck() }
        applicationScope.launch { runCatching { updateManager.cleanupStaleApks() } }
        val isDebug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (isDebug) {
            applicationScope.launch {
                runCatching { DebugSeed.seedIfEmpty(centsortDatabase) }
                    .onFailure { Log.w("CentsortSeed", "seed failed", it) }
            }
        }
    }
}
