package com.centsort.app.work

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.centsort.app.data.backup.BackupExporter
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.notifications.BackupNotifications
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import kotlinx.coroutines.flow.first

@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val exporter: BackupExporter,
    private val dataStore: SettingsDataStore
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = dataStore.backupSettings.first()
        val folderUri = settings.folderUri ?: return Result.failure()

        val last = settings.lastBackupAt ?: 0L
        if (last > 0 && System.currentTimeMillis() - last > 30L * 24 * 3600 * 1000) {
            BackupNotifications(applicationContext).showReminder()
        }

        val uri = createBackupUriInFolder(folderUri) ?: return Result.failure()
        return exporter.exportTo(uri).fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() }
        )
    }

    private fun createBackupUriInFolder(folderUri: String): Uri? {
        val tree = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUri))
            ?: return null
        val name = "backup_${LocalDate.now()}_${System.currentTimeMillis()}.zip"
        return tree.createFile("application/zip", name)?.uri
    }
}
