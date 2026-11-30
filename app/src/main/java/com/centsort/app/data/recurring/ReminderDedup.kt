package com.centsort.app.data.recurring

/**
 * Чистая логика дедупликации напоминаний о регулярных платежах.
 * Ключ напоминания = "paymentId:nextRunEpochDay" — после сдвига расписания
 * ключ меняется, и напоминание для нового периода придёт снова.
 */
object ReminderDedup {

    fun key(paymentId: String, nextRunEpochDay: Long): String =
        "$paymentId:$nextRunEpochDay"

    /** Кандидаты (id, nextRun), по которым ещё не было уведомления. */
    fun filterNew(
        candidates: List<Pair<String, Long>>,
        notified: Set<String>
    ): List<Pair<String, Long>> =
        candidates.filter { (id, run) -> key(id, run) !in notified }

    fun keysOf(candidates: List<Pair<String, Long>>): Set<String> =
        candidates.mapTo(mutableSetOf()) { (id, run) -> key(id, run) }

    /** Оставляет в [notified] только ключи, актуальные для текущих платежей. */
    fun prune(notified: Set<String>, validKeys: Set<String>): Set<String> =
        notified intersect validKeys
}
