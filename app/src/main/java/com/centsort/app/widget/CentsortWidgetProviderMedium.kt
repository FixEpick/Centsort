package com.centsort.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.centsort.app.R
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.util.formatKopecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Средний виджет 4×2: счёт, баланс, последние операции и кнопки
 * быстрого добавления расхода/дохода.
 */
class CentsortWidgetProviderMedium : AppWidgetProvider() {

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
                    val views = RemoteViews(context.packageName, R.layout.widget_centsort_medium)

                    val balance = runCatching { WidgetData.balance(context, accountId) }
                        .getOrDefault(0L)
                    views.setTextViewText(
                        R.id.widget_balance,
                        formatKopecks(balance, Locale.getDefault())
                    )

                    val accountName = runCatching {
                        WidgetData.accountName(context, accountId)
                    }.getOrNull()
                    views.setTextViewText(
                        R.id.widget_account,
                        accountName ?: context.getString(R.string.widget_all_accounts)
                    )

                    val recent = runCatching {
                        WidgetData.recentTransactions(context, accountId, RECENT_COUNT)
                    }.getOrDefault(emptyList())
                    val txIds = intArrayOf(R.id.widget_tx1, R.id.widget_tx2, R.id.widget_tx3)
                    for (i in txIds.indices) {
                        val tx = recent.getOrNull(i)
                        if (tx == null) {
                            views.setTextViewText(txIds[i], "")
                        } else {
                            val isExpense = tx.type == TransactionType.EXPENSE
                            val sign = if (isExpense) "−" else "+"
                            views.setTextViewText(
                                txIds[i],
                                "$sign${formatKopecks(tx.amountKopecks, Locale.getDefault())} ${tx.categoryName}"
                            )
                            views.setTextColor(
                                txIds[i],
                                if (isExpense) COLOR_EXPENSE else COLOR_INCOME
                            )
                        }
                    }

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
    ): android.app.PendingIntent {
        val intent = Intent(context, com.centsort.app.QuickAddActivity::class.java).apply {
            putExtra(com.centsort.app.QuickAddActivity.EXTRA_TRANSACTION_TYPE, type.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return android.app.PendingIntent.getActivity(
            context,
            widgetId * 10 + type.ordinal + 100,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                android.app.PendingIntent.FLAG_IMMUTABLE
        )
    }

    private companion object {
        const val RECENT_COUNT = 3
        const val COLOR_EXPENSE = 0xFFFF8A80.toInt()
        const val COLOR_INCOME = 0xFF69F0AE.toInt()
    }
}
