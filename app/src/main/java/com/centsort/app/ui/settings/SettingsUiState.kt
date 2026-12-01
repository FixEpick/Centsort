package com.centsort.app.ui.settings

import android.net.Uri
import com.centsort.app.data.backup.ImportMode
import com.centsort.app.data.backup.ImportPreview
import com.centsort.app.data.datastore.BackupSettings
import com.centsort.app.data.datastore.UserPreferences
import com.centsort.app.domain.model.BackupFrequency

data class SettingsUiState(
    val backupSettings: BackupSettings = BackupSettings(null, null, BackupFrequency.OFF, null),
    val userPrefs: UserPreferences? = null,
    val showPinSetup: Boolean = false,
    val isExporting: Boolean = false,
    val isParsing: Boolean = false,
    val isApplying: Boolean = false,
    val preview: ImportPreview? = null,
    val pendingImportUri: Uri? = null,
    val resultMessage: Int? = null,
    val errorsMessage: Int? = null,
    val importSummary: Pair<Int, Int>? = null,
    val insightsEnabled: Boolean = true
)
