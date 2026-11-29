package com.centsort.app.ui.scanner

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Шина запроса на открытие выбора файла чека.
 * Используется из AddTransactionBottomSheet: кнопка «Загрузить файл»
 * переводит на экран сканера и просит его сразу открыть file picker.
 */
object ReceiptImportBus {
    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val requests: SharedFlow<Unit> = _requests.asSharedFlow()

    fun request() {
        _requests.tryEmit(Unit)
    }
}
