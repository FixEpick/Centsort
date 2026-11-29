package com.centsort.app.ui.home

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Координатор плашки «Запись удалена» с таймером отмены.
 * Живёт в синглтоне, чтобы плашка отображалась в CentsortRoot
 * поверх нижней навигации даже при переключении вкладок.
 */
@Singleton
class PendingDeleteBus @Inject constructor() {

    data class State(
        val deadlineMillis: Long,
        val onUndo: () -> Unit
    )

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()

    fun show(onUndo: () -> Unit) {
        _state.value = State(
            deadlineMillis = System.currentTimeMillis() + DELETE_MILLIS,
            onUndo = onUndo
        )
    }

    fun undo() {
        _state.value?.onUndo?.invoke()
        _state.value = null
    }

    fun clear() {
        _state.value = null
    }

    companion object {
        const val DELETE_MILLIS = 5_000L
    }
}
