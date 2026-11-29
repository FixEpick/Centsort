package com.centsort.app.update

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

    private val _available = MutableStateFlow<AvailableUpdate?>(null)
    val available: StateFlow<AvailableUpdate?> = _available.asStateFlow()

    fun show(update: AvailableUpdate) {
        _available.value = update
    }

    fun dismiss() {
        _available.value = null
    }
}
