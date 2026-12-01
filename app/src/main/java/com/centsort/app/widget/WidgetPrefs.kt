package com.centsort.app.widget

import android.content.Context

/**
 * Настройки экземпляров виджетов: выбранный счёт (null — все счета).
 * Хранится в SharedPreferences по appWidgetId.
 */
object WidgetPrefs {
    private const val PREFS_NAME = "centsort_widget_prefs"
    private const val KEY_PREFIX = "account_"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** id счёта для виджета; null — «все счета». */
    fun getAccountId(context: Context, appWidgetId: Int): String? =
        prefs(context).getString(KEY_PREFIX + appWidgetId, null)

    fun setAccountId(context: Context, appWidgetId: Int, accountId: String?) {
        prefs(context).edit().apply {
            if (accountId == null) remove(KEY_PREFIX + appWidgetId)
            else putString(KEY_PREFIX + appWidgetId, accountId)
            apply()
        }
    }

    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove(KEY_PREFIX + appWidgetId).apply()
    }
}
