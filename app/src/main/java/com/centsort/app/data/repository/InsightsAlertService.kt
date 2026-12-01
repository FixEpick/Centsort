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
import kotlinx.coroutines.flow.first

/**
 * Уведомления об аномалиях при добавлении расхода:
 * прогноз перерасхода бюджета и крупные списания.
 * Дедупликация — через тот же DataStore-набор, что и бюджетные алерты.
 */
@Singleton
class InsightsAlertService @Inject constructor(
    private val database: CentsortDatabase,
    private val dataStore: SettingsDataStore,
    private val notifications: BudgetNotifications,
    @ApplicationContext private val context: Context
) {
    suspend fun onExpense(
        transactionId: String,
        dateEpochDay: Long,
        categoryId: String,
        amountKopecks: Long
    ) {
        if (!dataStore.insightsEnabled.first()) return

        val today = LocalDate.now()
        val month = YearMonth.from(LocalDate.ofEpochDay(dateEpochDay))

        // Прогноз перерасхода — только для текущего месяца
        if (month == YearMonth.from(today)) {
            checkBudgetForecast(month, categoryId)
        }

        checkLargeExpense(transactionId, dateEpochDay, amountKopecks)
    }

    private suspend fun checkBudgetForecast(month: YearMonth, categoryId: String) {
        val budget = database.budgetDao()
            .findByCategoryAndMonth(categoryId, month.year, month.monthValue)
            ?: return

        val today = LocalDate.now()
        val elapsedDays = today.dayOfMonth
        val daysInMonth = month.lengthOfMonth()
        val startDay = month.atDay(1).toEpochDay()
        val endDay = month.atEndOfMonth().toEpochDay()
        val spent = database.transactionDao()
            .sumExpenseByCategoryBetween(categoryId, startDay, endDay)
        val projected = InsightsCalculator.projectedMonthSpend(spent, elapsedDays, daysInMonth)
        if (projected <= budget.limitKopecks) return

        val key = "fc:${budget.id}:${month.year}-${month.monthValue}"
        if (key in dataStore.getNotifiedBudgetAlerts()) return
        dataStore.addNotifiedBudgetAlert(key)

        val categoryName = database.categoryDao().getById(categoryId)?.name ?: categoryId
        val locale = Locale.getDefault()
        notifications.showInsight(
            title = context.getString(R.string.notification_insight_forecast_title),
            text = context.getString(
                R.string.notification_insight_forecast_text,
                categoryName,
                formatKopecks(projected, locale),
                formatKopecks(budget.limitKopecks, locale)
            )
        )
    }

    private suspend fun checkLargeExpense(
        transactionId: String,
        dateEpochDay: Long,
        amountKopecks: Long
    ) {
        val month = YearMonth.from(LocalDate.ofEpochDay(dateEpochDay))
        val prevStart = month.minusMonths(3).atDay(1).toEpochDay()
        val monthStart = month.atDay(1).toEpochDay()
        val count = database.transactionDao().countExpenseBetween(prevStart, monthStart - 1)
        if (count == 0) return
        val total = database.transactionDao().sumExpenseBetween(prevStart, monthStart - 1)
        val avg = total / count
        if (!InsightsCalculator.isLargeExpense(amountKopecks, avg)) return

        val key = "lg:$transactionId"
        if (key in dataStore.getNotifiedBudgetAlerts()) return
        dataStore.addNotifiedBudgetAlert(key)

        val locale = Locale.getDefault()
        notifications.showInsight(
            title = context.getString(R.string.notification_insight_large_title),
            text = context.getString(
                R.string.notification_insight_large_text,
                formatKopecks(amountKopecks, locale)
            )
        )
    }
}
