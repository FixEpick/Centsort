package com.centsort.app.widget

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Шина запросов на обновление виджета (без Context — вызывается из репозиториев). */
object WidgetUpdateBus {
    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val requests: SharedFlow<Unit> = _requests.asSharedFlow()

    fun request() {
        _requests.tryEmit(Unit)
    }
}
