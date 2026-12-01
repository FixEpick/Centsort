package com.centsort.app.domain.model

/** Локальная подсказка/аномалия, вычисленная на устройстве без сети. */
sealed interface Insight {
    val id: String

    /** Прогноз перерасхода месячного бюджета по текущему темпу трат. */
    data class BudgetForecast(
        override val id: String,
        val budgetId: String,
        val categoryName: String,
        val categoryColor: Long,
        val spentKopecks: Long,
        val limitKopecks: Long,
        val projectedKopecks: Long
    ) : Insight

    /** Всплеск трат по категории относительно среднего за 3 месяца. */
    data class CategorySpike(
        override val id: String,
        val categoryId: String,
        val categoryName: String,
        val categoryColor: Long,
        val currentKopecks: Long,
        val averageKopecks: Long
    ) : Insight

    /** Крупное списание в текущем месяце. */
    data class LargeExpense(
        override val id: String,
        val transactionId: String,
        val amountKopecks: Long,
        val note: String?,
        val dateEpochDay: Long
    ) : Insight
}
