package com.centsort.app.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateBus
import com.centsort.app.update.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Результат ручной проверки для AboutScreen (up-to-date / failed). */
enum class UpdateCheckNotice { UP_TO_DATE, CHECK_FAILED }

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val manager: GitHubUpdateManager,
    private val bus: UpdateBus
) : ViewModel() {

    val available: StateFlow<UpdateBus.AvailableUpdate?> = bus.available

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _notice = MutableStateFlow<UpdateCheckNotice?>(null)
    val notice: StateFlow<UpdateCheckNotice?> = _notice.asStateFlow()

    /** null — не качаем; 0..100 — прогресс; -1 — ошибка загрузки. */
    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress: StateFlow<Int?> = _downloadProgress.asStateFlow()

    /** Детали ошибки загрузки (HTTP-код, таймаут и т.п.) для показа в диалоге. */
    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError.asStateFlow()

    private val _permissionRequired = MutableStateFlow(false)
    val permissionRequired: StateFlow<Boolean> = _permissionRequired.asStateFlow()

    fun checkForUpdates() {
        if (_isChecking.value) return
        viewModelScope.launch {
            _isChecking.value = true
            _notice.value = null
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
                UpdateCheckResult.UpToDate -> _notice.value = UpdateCheckNotice.UP_TO_DATE
                UpdateCheckResult.CheckFailed -> _notice.value = UpdateCheckNotice.CHECK_FAILED
            }
            _isChecking.value = false
        }
    }

    fun consumeNotice() {
        _notice.value = null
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
