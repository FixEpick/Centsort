package com.centsort.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.R
import com.centsort.app.data.backup.BackupExporter
import com.centsort.app.data.backup.BackupImporter
import com.centsort.app.data.backup.ImportMode
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.domain.model.BackupFrequency
import androidx.work.WorkInfo
import com.centsort.app.work.BackupScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val importer: BackupImporter,
    private val exporter: BackupExporter,
    private val scheduler: BackupScheduler,
    private val dataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    /** true после «Сделать бэкап сейчас» — реагируем только на свежий WorkInfo. */
    private var manualBackupPending = false

    init {
        viewModelScope.launch {
            dataStore.backupSettings.collect { settings ->
                _uiState.update { it.copy(backupSettings = settings) }
            }
        }
        viewModelScope.launch {
            dataStore.userPreferences.collect { prefs ->
                _uiState.update { it.copy(userPrefs = prefs) }
            }
        }
        viewModelScope.launch {
            dataStore.insightsEnabled.collect { enabled ->
                _uiState.update { it.copy(insightsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            scheduler.observeManualBackup().collect { workInfos ->
                if (!manualBackupPending) return@collect
                val latest = workInfos.maxByOrNull { it.runAttemptCount }
                    ?: return@collect
                when (latest.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        manualBackupPending = false
                        _uiState.update {
                            it.copy(resultMessage = R.string.settings_backup_done)
                        }
                    }
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                        manualBackupPending = false
                        _uiState.update {
                            it.copy(resultMessage = R.string.settings_backup_failed)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun onExport(uri: Uri) {
        _uiState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            exporter.exportTo(uri)
                .onSuccess {
                    _uiState.update {
                        it.copy(isExporting = false, resultMessage = R.string.settings_export_ok)
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(isExporting = false, resultMessage = R.string.settings_export_fail)
                    }
                }
        }
    }

    fun onImportPicked(uri: Uri) {
        _uiState.update { it.copy(isParsing = true) }
        viewModelScope.launch {
            importer.parse(uri)
                .onSuccess { preview ->
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            preview = preview,
                            pendingImportUri = uri
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            resultMessage = R.string.settings_import_fail
                        )
                    }
                }
        }
    }

    fun onConfirmImport(mode: ImportMode) {
        val uri = _uiState.value.pendingImportUri ?: return
        _uiState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            importer.apply(uri, mode)
                .onSuccess { result ->
                    val inserted = result.inserted.values.sum()
                    val skipped = result.skipped.values.sum()
                    _uiState.update {
                        it.copy(
                            isApplying = false,
                            preview = null,
                            pendingImportUri = null,
                            importSummary = inserted to skipped
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isApplying = false,
                            resultMessage = R.string.settings_import_fail
                        )
                    }
                }
        }
    }

    fun onCancelImport() {
        _uiState.update { it.copy(preview = null, pendingImportUri = null) }
    }

    fun onPickFolder(uri: Uri) {
        viewModelScope.launch {
            dataStore.setBackupFolder(uri.toString())
        }
    }

    fun onClearFolder() {
        viewModelScope.launch {
            dataStore.setBackupFolder(null)
        }
    }

    fun onFrequencyChange(freq: BackupFrequency) {
        viewModelScope.launch {
            dataStore.setFrequency(freq)
            scheduler.schedule(freq)
        }
    }

    fun onBackupNow() {
        manualBackupPending = true
        scheduler.triggerNow()
        _uiState.update { it.copy(resultMessage = R.string.settings_backup_now_started) }
    }

    fun onPinSetupClick() {
        _uiState.update { it.copy(showPinSetup = true) }
    }

    fun onPinSetupDismiss() {
        _uiState.update { it.copy(showPinSetup = false) }
    }

    fun onPinDisable() {
        viewModelScope.launch {
            dataStore.setPinHash(null)
        }
    }

    fun onBiometricToggle(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.setBiometricEnabled(enabled)
        }
    }

    fun onInsightsToggle(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.setInsightsEnabled(enabled)
        }
    }

    fun consumeResultMessage() {
        _uiState.update { it.copy(resultMessage = null, errorsMessage = null, importSummary = null) }
    }
}
