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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    private var saveJob: Job? = null

    private val settingsDraft = combine(repository.settings, draft) { s, d -> s to d }

    val uiState: StateFlow<FamilyBudgetUiState> = combine(
        settingsDraft, discovered, status, report, busy
    ) { (s, d), dev, msg, rep, b ->
        d.copy(
            enabled = s.enabled,
            authorName = d.authorName.ifEmpty { s.authorName ?: "" },
            password = d.password.ifEmpty { s.password ?: "" },
            passwordSet = !s.password.isNullOrBlank(),
            syncMethod = d.syncMethod,
            folderUri = s.folderUri,
            isSyncing = b,
            statusMessage = msg,
            discoveredDevices = dev,
            lastReport = rep
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FamilyBudgetUiState())

    init {
        // Сидим draft из сохранённых настроек, чтобы enabled/syncMethod
        // не расходились с DataStore.
        viewModelScope.launch {
            repository.settings.collect { s ->
                draft.value = draft.value.copy(
                    enabled = s.enabled,
                    syncMethod = FamilySyncMethod.from(s.syncMethod)
                )
            }
        }
    }

    fun onAuthorChange(v: String) {
        draft.value = draft.value.copy(authorName = v)
        schedulePersist()
    }

    fun onPasswordChange(v: String) {
        draft.value = draft.value.copy(password = v)
        schedulePersist()
    }

    fun onMethodChange(m: FamilySyncMethod) {
        draft.value = draft.value.copy(syncMethod = m)
        viewModelScope.launch { persistDraft() }
    }

    /** Дебаунс ~800 мс: текст в поле и DataStore не расходятся. */
    private fun schedulePersist() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(800)
            persistDraft()
        }
    }

    /** Сохраняет draft; пустые поля не затирают уже сохранённые значения. */
    private suspend fun persistDraft() {
        val d = draft.value
        val s = repository.settings.first()
        repository.saveSettings(
            enabled = d.enabled,
            authorName = d.authorName.ifEmpty { s.authorName },
            password = d.password.ifEmpty { s.password },
            method = d.syncMethod
        )
    }

    private fun hasCredentials(): Boolean {
        val s = uiState.value
        return s.authorName.isNotBlank() && s.password.isNotBlank()
    }

    fun onSave() {
        viewModelScope.launch {
            busy.value = true
            runCatching { persistDraft() }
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
        if (!hasCredentials()) {
            status.value = "credentials_missing"
            return
        }
        viewModelScope.launch {
            busy.value = true
            status.value = null
            runCatching { persistDraft() }
            val result = runCatching {
                when (draft.value.syncMethod) {
                    FamilySyncMethod.FOLDER -> {
                        repository.exportToFolder()
                        repository.importFromFolder()
                    }
                    FamilySyncMethod.P2P -> repository.syncP2P()
                }
            }.getOrElse { Result.failure(it) }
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
        if (!hasCredentials()) {
            status.value = "credentials_missing"
            return
        }
        viewModelScope.launch {
            busy.value = true
            runCatching { persistDraft() }
            discovered.value = runCatching { repository.discoverDevices() }
                .getOrDefault(emptyList())
            busy.value = false
        }
    }

    fun onExportFile(uri: Uri) {
        if (!hasCredentials()) {
            status.value = "credentials_missing"
            return
        }
        viewModelScope.launch {
            busy.value = true
            runCatching { persistDraft() }
            repository.exportToFile(uri)
                .onSuccess { status.value = "file_exported" }
                .onFailure { status.value = "sync_error" }
            busy.value = false
        }
    }

    fun onImportFile(uri: Uri) {
        if (!hasCredentials()) {
            status.value = "credentials_missing"
            return
        }
        viewModelScope.launch {
            busy.value = true
            runCatching { persistDraft() }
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
