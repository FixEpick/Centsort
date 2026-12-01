package com.centsort.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.centsort.app.QuickAddActivity
import com.centsort.app.R
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.util.formatKopecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

class CentsortWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for (id in appWidgetIds) {
                    val accountId = WidgetPrefs.getAccountId(context, id)
                    val balanceText = runCatching {
                        WidgetData.balance(context, accountId)
                    }.getOrDefault(0L)
                        .let { formatKopecks(it, Locale.getDefault()) }
                    val views = RemoteViews(context.packageName, R.layout.widget_centsort)
                    views.setTextViewText(R.id.widget_balance, balanceText)
                    views.setOnClickPendingIntent(
                        R.id.widget_expense,
                        pendingIntent(context, TransactionType.EXPENSE, id)
                    )
                    views.setOnClickPendingIntent(
                        R.id.widget_income,
                        pendingIntent(context, TransactionType.INCOME, id)
                    )
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
        super.onDeleted(context, appWidgetIds)
    }

    private fun pendingIntent(
        context: Context,
        type: TransactionType,
        widgetId: Int
    ): PendingIntent {
        val intent = Intent(context, QuickAddActivity::class.java).apply {
            putExtra(QuickAddActivity.EXTRA_TRANSACTION_TYPE, type.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            widgetId * 10 + type.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
