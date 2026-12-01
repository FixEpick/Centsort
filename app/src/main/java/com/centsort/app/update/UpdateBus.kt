package com.centsort.app.update

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Мост между проверкой обновлений (AboutScreen / silent check) и диалогом в CentsortRoot. */
@Singleton
class UpdateBus @Inject constructor() {

    data class AvailableUpdate(
        val version: String,
        val changelog: String,
        val apkUrl: String
    )

    /** Результат установки APK через PackageInstaller (для snackbar в UI). */
    data class InstallEvent(val success: Boolean, val message: String)

    private val _available = MutableStateFlow<AvailableUpdate?>(null)
    val available: StateFlow<AvailableUpdate?> = _available.asStateFlow()

    private val _installEvents = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 4)
    val installEvents: SharedFlow<InstallEvent> = _installEvents.asSharedFlow()

    /** Счётчик запросов открыть диалог обновления (deep-link из уведомления). */
    private val _updateDialogRequests = MutableStateFlow(0)
    val updateDialogRequests: StateFlow<Int> = _updateDialogRequests.asStateFlow()

    fun requestUpdateDialog() {
        _updateDialogRequests.value += 1
    }

    fun show(update: AvailableUpdate) {
        _available.value = update
    }

    fun dismiss() {
        _available.value = null
    }

    fun postInstallEvent(event: InstallEvent) {
        _installEvents.tryEmit(event)
    }
}
