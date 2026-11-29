package com.centsort.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.centsort.app.QuickAddActivity
import com.centsort.app.R
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.util.formatKopecks
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun database(): CentsortDatabase
}

class CentsortWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val balanceText = runCatching { computeTotalBalance(context) }
                    .getOrDefault(0L)
                    .let { formatKopecks(it, Locale.getDefault()) }
                for (id in appWidgetIds) {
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

    private suspend fun computeTotalBalance(context: Context): Long {
        val db = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java
        ).database()
        var total = 0L
        db.accountDao().getAll()
            .filter { !it.isArchived }
            .forEach { account ->
                val income = db.transactionDao().sumIncomeByAccount(account.id)
                val expense = db.transactionDao().sumExpenseByAccount(account.id)
                val incTransfers = db.transferDao().sumIncomingForAccount(account.id)
                val outTransfers = db.transferDao().sumOutgoingForAccount(account.id)
                total += account.initialBalanceKopecks + income - expense + incTransfers - outTransfers
            }
        return total
    }

    private fun pendingIntent(context: Context, type: TransactionType, widgetId: Int): PendingIntent {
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