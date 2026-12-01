package com.centsort.app.data.repository

import com.centsort.app.data.local.dao.BudgetWithCategory
import com.centsort.app.data.local.dao.CategoryMonthSum
import com.centsort.app.domain.model.Insight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class InsightsCalculatorTest {

    private val month = YearMonth.of(2026, 12)
    private val monthKey = "2026-12"

    private fun budget(
        id: String = "b1",
        categoryId: String = "cat1",
        limit: Long = 100_000L
    ) = BudgetWithCategory(
        id = id, categoryId = categoryId, year = 2026, month = 12,
        limitKopecks = limit, notifyOnExceed = true,
        createdAt = 1L, updatedAt = 1L,
        categoryName = "Food", categoryColor = 0L
    )

    @Test
    fun `projectedMonthSpend scales linearly`() {
        // 10 дней из 30, потрачено 300 -> прогноз 900
        assertEquals(900L, InsightsCalculator.projectedMonthSpend(300L, 10, 30))
        assertEquals(0L, InsightsCalculator.projectedMonthSpend(300L, 0, 30))
    }

    @Test
    fun `forecast insight only for current month`() {
        val today = LocalDate.of(2026, 12, 15) // 15 из 31 дня
        val spent = 60_000L
        // прогноз = 60000 * 31 / 15 = 124000 > 100000
        val insights = InsightsCalculator.build(
            month = month,
            budgets = listOf(budget()),
            categoryInfo = emptyMap(),
            spentByCategory = mapOf("cat1" to spent),
            categoryMonthSums = emptyList(),
            monthExpenses = emptyList(),
            avgExpenseKopecks = 0L,
            today = today
        )
        val forecast = insights.filterIsInstance<Insight.BudgetForecast>()
        assertEquals(1, forecast.size)
        assertEquals(124_000L, forecast[0].projectedKopecks)
    }

    @Test
    fun `no forecast for past month`() {
        val insights = InsightsCalculator.build(
            month = month,
            budgets = listOf(budget()),
            categoryInfo = emptyMap(),
            spentByCategory = mapOf("cat1" to 60_000L),
            categoryMonthSums = emptyList(),
            monthExpenses = emptyList(),
            avgExpenseKopecks = 0L,
            today = LocalDate.of(2027, 1, 5)
        )
        assertTrue(insights.filterIsInstance<Insight.BudgetForecast>().isEmpty())
    }

    @Test
    fun `category spike requires 1_5x average and minimum average`() {
        val sums = listOf(
            CategoryMonthSum("cat1", monthKey, 60_000L),
            CategoryMonthSum("cat1", "2026-11", 30_000L),
            CategoryMonthSum("cat1", "2026-10", 30_000L),
            CategoryMonthSum("cat1", "2026-09", 30_000L)
        )
        // среднее = 30000, текущий 60000 = ровно 2x -> всплеск
        val insights = InsightsCalculator.build(
            month = month,
            budgets = emptyList(),
            categoryInfo = mapOf("cat1" to CategoryInfo("Food", 0L)),
            spentByCategory = emptyMap(),
            categoryMonthSums = sums,
            monthExpenses = emptyList(),
            avgExpenseKopecks = 0L,
            today = LocalDate.of(2027, 1, 1)
        )
        val spikes = insights.filterIsInstance<Insight.CategorySpike>()
        assertEquals(1, spikes.size)
        assertEquals(30_000L, spikes[0].averageKopecks)
    }

    @Test
    fun `no spike when average too small`() {
        val sums = listOf(
            CategoryMonthSum("cat1", monthKey, 5_000L),
            CategoryMonthSum("cat1", "2026-11", 1_000L),
            CategoryMonthSum("cat1", "2026-10", 1_000L),
            CategoryMonthSum("cat1", "2026-09", 1_000L)
        )
        val insights = InsightsCalculator.build(
            month = month,
            budgets = emptyList(),
            categoryInfo = mapOf("cat1" to CategoryInfo("Food", 0L)),
            spentByCategory = emptyMap(),
            categoryMonthSums = sums,
            monthExpenses = emptyList(),
            avgExpenseKopecks = 0L,
            today = LocalDate.of(2027, 1, 1)
        )
        assertTrue(insights.filterIsInstance<Insight.CategorySpike>().isEmpty())
    }

    @Test
    fun `large expense threshold is max of floor and triple average`() {
        assertEquals(100_000L, InsightsCalculator.largeExpenseThreshold(0L))
        assertEquals(100_000L, InsightsCalculator.largeExpenseThreshold(20_000L))
        assertEquals(150_000L, InsightsCalculator.largeExpenseThreshold(50_000L))
        assertTrue(InsightsCalculator.isLargeExpense(100_001L, 0L))
        assertTrue(!InsightsCalculator.isLargeExpense(100_000L, 0L))
    }

    @Test
    fun `large expenses limited to top 3`() {
        val expenses = (1..5).map {
            MonthExpense("tx$it", 200_000L + it, null, 1L)
        }
        val insights = InsightsCalculator.build(
            month = month,
            budgets = emptyList(),
            categoryInfo = emptyMap(),
            spentByCategory = emptyMap(),
            categoryMonthSums = emptyList(),
            monthExpenses = expenses,
            avgExpenseKopecks = 0L,
            today = LocalDate.of(2027, 1, 1)
        )
        val large = insights.filterIsInstance<Insight.LargeExpense>()
        assertEquals(3, large.size)
        // отсортированы по убыванию суммы
        assertEquals(200_005L, large[0].amountKopecks)
    }
}
