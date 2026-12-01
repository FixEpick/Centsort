package com.centsort.app.ui.family

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.family.DiscoveredDevice
import com.centsort.app.data.repository.FamilySyncMethod
import com.centsort.app.data.repository.FamilySyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FamilyBudgetViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: FamilySyncRepository,
    private val dataStore: SettingsDataStore
) : ViewModel() {

    private val draft = MutableStateFlow(FamilyBudgetUiState())
    private val discovered = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    private val status = MutableStateFlow<String?>(null)
    private val report = MutableStateFlow<com.centsort.app.data.family.FamilyMergeReport?>(null)
    private val busy = MutableStateFlow(false)

    private val settingsDraft = combine(repository.settings, draft) { s, d -> s to d }

    val uiState: StateFlow<FamilyBudgetUiState> = combine(
        settingsDraft, discovered, status, report, busy
    ) { (s, d), dev, msg, rep, b ->
        d.copy(
            enabled = s.enabled,
            authorName = d.authorName.ifEmpty { s.authorName ?: "" },
            password = d.password.ifEmpty { s.password ?: "" },
            passwordSet = !s.password.isNullOrBlank(),
            syncMethod = FamilySyncMethod.from(s.syncMethod),
            folderUri = s.folderUri,
            isSyncing = b,
            statusMessage = msg,
            discoveredDevices = dev,
            lastReport = rep
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FamilyBudgetUiState())

    fun onAuthorChange(v: String) { draft.value = draft.value.copy(authorName = v) }
    fun onPasswordChange(v: String) { draft.value = draft.value.copy(password = v) }
    fun onMethodChange(m: FamilySyncMethod) { draft.value = draft.value.copy(syncMethod = m) }

    fun onSave() {
        val d = draft.value
        viewModelScope.launch {
            busy.value = true
            repository.saveSettings(
                enabled = d.enabled,
                authorName = d.authorName,
                password = d.password.ifEmpty { null },
                method = d.syncMethod
            )
            busy.value = false
            status.value = "saved"
        }
    }

    fun onToggleEnabled(enabled: Boolean) {
        draft.value = draft.value.copy(enabled = enabled)
        onSave()
    }

    fun onFolderPicked(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            repository.setFolderUri(uri.toString())
            status.value = "folder_set"
        }
    }

    fun onSyncNow() {
        viewModelScope.launch {
            busy.value = true
            status.value = null
            val result = when (draft.value.syncMethod) {
                FamilySyncMethod.FOLDER -> {
                    repository.exportToFolder()
                    repository.importFromFolder()
                }
                FamilySyncMethod.P2P -> repository.syncP2P()
            }
            result.onSuccess { rep ->
                report.value = rep
                status.value = if (rep.totalChanges > 0) "synced_changes" else "synced_none"
            }.onFailure {
                status.value = "sync_error"
            }
            busy.value = false
        }
    }

    fun onDiscover() {
        viewModelScope.launch {
            busy.value = true
            discovered.value = repository.discoverDevices()
            busy.value = false
        }
    }

    fun onExportFile(uri: Uri) {
        viewModelScope.launch {
            busy.value = true
            repository.exportToFile(uri)
                .onSuccess { status.value = "file_exported" }
                .onFailure { status.value = "sync_error" }
            busy.value = false
        }
    }

    fun onImportFile(uri: Uri) {
        viewModelScope.launch {
            busy.value = true
            repository.importFromFile(uri)
                .onSuccess { rep ->
                    report.value = rep
                    status.value = if (rep.totalChanges > 0) "synced_changes" else "synced_none"
                }
                .onFailure { status.value = "sync_error" }
            busy.value = false
        }
    }

    fun onStatusConsumed() { status.value = null }
}
