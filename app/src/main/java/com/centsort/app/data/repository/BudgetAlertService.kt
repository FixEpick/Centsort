package com.centsort.app.data.repository

import android.content.Context
import com.centsort.app.R
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.notifications.BudgetNotifications
import com.centsort.app.util.formatKopecks
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks whether an expense pushed a category over its monthly budget
 * and posts a one-time-per-month notification (deduplicated via DataStore).
 */
@Singleton
class BudgetAlertService @Inject constructor(
    private val database: CentsortDatabase,
    private val dataStore: SettingsDataStore,
    private val notifications: BudgetNotifications,
    @ApplicationContext private val context: Context
) {
    suspend fun onExpense(dateEpochDay: Long, categoryId: String, amountKopecks: Long) {
        val month = YearMonth.from(LocalDate.ofEpochDay(dateEpochDay))
        val budget = database.budgetDao()
            .findByCategoryAndMonth(categoryId, month.year, month.monthValue)
            ?: return
        if (!budget.notifyOnExceed) return

        val startDay = month.atDay(1).toEpochDay()
        val endDay = month.atEndOfMonth().toEpochDay()
        val spent = database.transactionDao()
            .sumExpenseByCategoryBetween(categoryId, startDay, endDay) ?: 0L
        if (spent <= budget.limitKopecks) return

        val key = "${budget.id}:${month.year}-${month.monthValue}"
        if (key in dataStore.getNotifiedBudgetAlerts()) return
        dataStore.addNotifiedBudgetAlert(key)

        val categoryName = database.categoryDao().getById(categoryId)?.name
            ?: categoryId
        val locale = Locale.getDefault()
        notifications.showExceeded(
            title = context.getString(R.string.notification_budget_exceeded_title),
            text = context.getString(
                R.string.notification_budget_exceeded_text,
                categoryName,
                formatKopecks(spent, locale),
                formatKopecks(budget.limitKopecks, locale)
            )
        )
    }
}
