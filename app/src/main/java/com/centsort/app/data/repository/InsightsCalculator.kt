package com.centsort.app.data.repository

import com.centsort.app.data.local.dao.BudgetWithCategory
import com.centsort.app.data.local.dao.CategoryMonthSum
import com.centsort.app.domain.model.Insight
import java.time.LocalDate
import java.time.YearMonth

/**
 * Чистая математика подсказок — без Android-зависимостей, покрыта юнит-тестами.
 * Все суммы в копейках (Long).
 */
object InsightsCalculator {

    /** Минимальный средний расход по категории, при котором всплеск имеет смысл (100 ₽). */
    const val SPIKE_MIN_AVERAGE_KOPECKS = 10_000L

    /** Порог «крупного списания»: не ниже 1000 ₽ и не ниже 3× среднего чека за 3 месяца. */
    const val LARGE_EXPENSE_MIN_KOPECKS = 100_000L
    const val LARGE_EXPENSE_AVG_MULTIPLIER = 3L

    /** Прогноз расхода на конец месяца: spent * daysInMonth / elapsedDays. */
    fun projectedMonthSpend(spentKopecks: Long, elapsedDays: Int, daysInMonth: Int): Long {
        if (elapsedDays <= 0 || daysInMonth <= 0) return 0L
        return spentKopecks * daysInMonth / elapsedDays
    }

    /** Всплеск: текущий месяц > 1.5× среднего за 3 месяца и среднее достаточно велико. */
    fun isCategorySpike(currentKopecks: Long, averageKopecks: Long): Boolean =
        averageKopecks >= SPIKE_MIN_AVERAGE_KOPECKS &&
            currentKopecks > averageKopecks * 3 / 2

    /** Порог крупного списания от среднего чека за 3 месяца. */
    fun largeExpenseThreshold(avgExpenseKopecks: Long): Long =
        maxOf(LARGE_EXPENSE_MIN_KOPECKS, avgExpenseKopecks * LARGE_EXPENSE_AVG_MULTIPLIER)

    fun isLargeExpense(amountKopecks: Long, avgExpenseKopecks: Long): Boolean =
        amountKopecks > largeExpenseThreshold(avgExpenseKopecks)

    /**
     * Собирает список подсказок за [month].
     *
     * @param budgets бюджеты месяца с именами категорий
     * @param categoryInfo имена и цвета категорий расходов (categoryId → name/color)
     * @param spentByCategory расходы месяца по категориям
     * @param categoryMonthSums расходы по категориям за месяц+3 предыдущих (yearMonth = "YYYY-MM")
     * @param monthExpenses все EXPENSE-транзакции месяца (id, сумма, дата, заметка)
     * @param avgExpenseKopecks средний чек за 3 предыдущих месяца (0 если нет данных)
     * @param today текущая дата (для прогноза; null — считать месяц завершённым)
     */
    fun build(
        month: YearMonth,
        budgets: List<BudgetWithCategory>,
        categoryInfo: Map<String, CategoryInfo>,
        spentByCategory: Map<String, Long>,
        categoryMonthSums: List<CategoryMonthSum>,
        monthExpenses: List<MonthExpense>,
        avgExpenseKopecks: Long,
        today: LocalDate?
    ): List<Insight> {
        val result = mutableListOf<Insight>()
        val daysInMonth = month.lengthOfMonth()
        val currentDay = today?.takeIf { YearMonth.from(it) == month }?.dayOfMonth
        val isCurrentMonth = currentDay != null
        val elapsedDays = currentDay ?: daysInMonth

        // 1. Прогноз перерасхода бюджета — только для текущего месяца
        if (isCurrentMonth) {
            budgets.forEach { b ->
                val spent = spentByCategory[b.categoryId] ?: 0L
                val projected = projectedMonthSpend(spent, elapsedDays, daysInMonth)
                if (projected > b.limitKopecks) {
                    result += Insight.BudgetForecast(
                        id = "bf:${b.id}",
                        budgetId = b.id,
                        categoryName = b.categoryName,
                        categoryColor = b.categoryColor,
                        spentKopecks = spent,
                        limitKopecks = b.limitKopecks,
                        projectedKopecks = projected
                    )
                }
            }
        }

        // 2. Всплески по категориям: текущий месяц vs среднее за 3 предыдущих
        val monthKey = "%04d-%02d".format(month.year, month.monthValue)
        val prevKeys = (1..3).map { offset ->
            val prev = month.minusMonths(offset.toLong())
            "%04d-%02d".format(prev.year, prev.monthValue)
        }.toSet()
        val currentByCategory = categoryMonthSums
            .filter { it.yearMonth == monthKey }
            .associate { it.categoryId to it.total }
        val prevSumByCategory = categoryMonthSums
            .filter { it.yearMonth in prevKeys }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.total } }
        currentByCategory.forEach { (categoryId, current) ->
            val prevSum = prevSumByCategory[categoryId] ?: 0L
            val average = prevSum / 3
            if (isCategorySpike(current, average)) {
                val cat = categoryInfo[categoryId]
                result += Insight.CategorySpike(
                    id = "cs:$categoryId:$monthKey",
                    categoryId = categoryId,
                    categoryName = cat?.name ?: categoryId,
                    categoryColor = cat?.color ?: 0L,
                    currentKopecks = current,
                    averageKopecks = average
                )
            }
        }

        // 3. Крупные списания месяца
        val threshold = largeExpenseThreshold(avgExpenseKopecks)
        monthExpenses
            .filter { it.amountKopecks > threshold }
            .sortedByDescending { it.amountKopecks }
            .take(3)
            .forEach { tx ->
                result += Insight.LargeExpense(
                    id = "le:${tx.id}",
                    transactionId = tx.id,
                    amountKopecks = tx.amountKopecks,
                    note = tx.note,
                    dateEpochDay = tx.dateEpochDay
                )
            }

        return result.take(MAX_INSIGHTS)
    }

    const val MAX_INSIGHTS = 5
}

/** Имя и цвет категории для отображения подсказки. */
data class CategoryInfo(val name: String, val color: Long)

/** Минимальная проекция расхода для калькулятора. */
data class MonthExpense(
    val id: String,
    val amountKopecks: Long,
    val note: String?,
    val dateEpochDay: Long
)
