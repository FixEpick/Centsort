package com.centsort.app.data.recurring

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Хранит ключи уже показанных напоминаний о регулярных платежах
 * (SharedPreferences, без БД — чтобы не раздувать схему).
 */
@Singleton
class RecurringReminderStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun notified(): Set<String> =
        prefs.getStringSet(KEY_NOTIFIED, emptySet())?.toSet() ?: emptySet()

    fun mark(keys: Set<String>) {
        if (keys.isEmpty()) return
        val merged = notified() + keys
        prefs.edit().putStringSet(KEY_NOTIFIED, merged).apply()
    }

    /** Удаляет устаревшие ключи (платёж удалён или next_run сдвинулся). */
    fun prune(validKeys: Set<String>) {
        val current = notified()
        val pruned = ReminderDedup.prune(current, validKeys)
        if (pruned.size != current.size) {
            prefs.edit().putStringSet(KEY_NOTIFIED, pruned).apply()
        }
    }

    private companion object {
        const val PREFS_NAME = "recurring_reminders"
        const val KEY_NOTIFIED = "notified_keys"
    }
}
