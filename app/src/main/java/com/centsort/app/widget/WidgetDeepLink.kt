package com.centsort.app.widget

import com.centsort.app.data.local.model.TransactionType
import kotlinx.coroutines.channels.Channel

object WidgetDeepLink {
    // BUFFERED: события не теряются; два быстрых тапа откроют шторку дважды по очереди.
    val channel = Channel<TransactionType>(Channel.BUFFERED)

    fun send(type: TransactionType) {
        channel.trySend(type)
    }
}
