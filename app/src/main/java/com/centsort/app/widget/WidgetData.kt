package com.centsort.app.widget

import android.content.Context
import com.centsort.app.data.local.dao.TransactionWithCategory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDataEntryPoint {
    fun database(): com.centsort.app.data.local.CentsortDatabase
}

/** Общие вычисления для виджетов: баланс и последние операции по счёту. */
object WidgetData {

    private fun db(context: Context) = EntryPointAccessors.fromApplication(
        context.applicationContext,
        WidgetDataEntryPoint::class.java
    ).database()

    /** Баланс: по одному счёту или сумма всех активных счетов (accountId == null). */
    suspend fun balance(context: Context, accountId: String?): Long {
        val database = db(context)
        val accounts = database.accountDao().getAll()
            .filter { !it.isArchived && (accountId == null || it.id == accountId) }
        var total = 0L
        accounts.forEach { account ->
            val income = database.transactionDao().sumIncomeByAccount(account.id)
            val expense = database.transactionDao().sumExpenseByAccount(account.id)
            val incTransfers = database.transferDao().sumIncomingForAccount(account.id)
            val outTransfers = database.transferDao().sumOutgoingForAccount(account.id)
            total += account.initialBalanceKopecks + income - expense + incTransfers - outTransfers
        }
        return total
    }

    /** Имя счёта для заголовка виджета; null — «все счета». */
    suspend fun accountName(context: Context, accountId: String?): String? {
        if (accountId == null) return null
        return db(context).accountDao().getById(accountId)?.name
    }

    /** Последние операции (опционально по счёту). */
    suspend fun recentTransactions(
        context: Context,
        accountId: String?,
        limit: Int
    ): List<TransactionWithCategory> {
        val all = db(context).transactionDao().getLatestWithCategory(limit * 3)
        return if (accountId == null) {
            all.take(limit)
        } else {
            all.filter { it.accountId == accountId }.take(limit)
        }
    }
}
