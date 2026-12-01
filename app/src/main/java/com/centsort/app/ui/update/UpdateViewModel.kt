package com.centsort.app.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateBus
import com.centsort.app.update.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Одноразовое UI-событие результата ручной проверки обновлений. */
sealed interface UpdateNotice {
    data object UpToDate : UpdateNotice
    data class CheckFailed(val detail: String?) : UpdateNotice
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val manager: GitHubUpdateManager,
    private val bus: UpdateBus
) : ViewModel() {

    val available: StateFlow<UpdateBus.AvailableUpdate?> = bus.available

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _notices = MutableSharedFlow<UpdateNotice>(extraBufferCapacity = 4)
    val notices: SharedFlow<UpdateNotice> = _notices.asSharedFlow()

    /** null — не качаем; 0..100 — прогресс; -1 — ошибка загрузки. */
    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress: StateFlow<Int?> = _downloadProgress.asStateFlow()

    /** Детали ошибки загрузки (HTTP-код, таймаут и т.п.) для показа в диалоге. */
    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError.asStateFlow()

    private val _permissionRequired = MutableStateFlow(false)
    val permissionRequired: StateFlow<Boolean> = _permissionRequired.asStateFlow()

    fun checkForUpdates(isManual: Boolean = true) {
        if (_isChecking.value) return
        viewModelScope.launch {
            _isChecking.value = true
            when (val result = manager.checkForUpdates()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    bus.show(
                        UpdateBus.AvailableUpdate(
                            version = result.version,
                            changelog = result.changelog,
                            apkUrl = result.apkUrl
                        )
                    )
                }
                UpdateCheckResult.UpToDate ->
                    if (isManual) _notices.emit(UpdateNotice.UpToDate)
                is UpdateCheckResult.CheckFailed ->
                    if (isManual) _notices.emit(UpdateNotice.CheckFailed(result.detail))
            }
            _isChecking.value = false
        }
    }

    fun startDownload() {
        val update = bus.available.value ?: return
        if (!manager.canInstallPackages()) {
            _permissionRequired.value = true
            manager.openInstallPermissionSettings()
            return
        }
        _permissionRequired.value = false
        _downloadProgress.value = 0
        _downloadError.value = null
        viewModelScope.launch {
            try {
                manager.downloadApk(update.apkUrl).collect { percent ->
                    _downloadProgress.value = percent
                }
                if (manager.canInstallPackages()) {
                    manager.installDownloadedApk()
                } else {
                    manager.openInstallPermissionSettings()
                }
            } catch (e: Exception) {
                _downloadProgress.value = -1
                _downloadError.value =
                    "${e.javaClass.simpleName}: ${e.message ?: "unknown"}"
            }
        }
    }

    fun dismiss() {
        bus.dismiss()
        _downloadProgress.value = null
        _downloadError.value = null
        _permissionRequired.value = false
    }
}
