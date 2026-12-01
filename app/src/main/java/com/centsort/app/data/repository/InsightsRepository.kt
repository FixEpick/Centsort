package com.centsort.app.data.repository

import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.dao.BudgetWithCategory
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Insight
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Вычисляет локальные подсказки и аномалии по данным Room.
 * Никаких сетевых вызовов — только SQL-агрегации по TransactionEntity.
 */
@Singleton
class InsightsRepository @Inject constructor(
    private val database: CentsortDatabase,
    private val dataStore: SettingsDataStore
) {

    private data class Inputs(
        val budgets: List<BudgetWithCategory>,
        val spentByCategory: Map<String, Long>,
        val categoryMonthSums: List<com.centsort.app.data.local.dao.CategoryMonthSum>,
        val monthExpenses: List<MonthExpense>,
        val avgExpenseKopecks: Long
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeInsights(month: YearMonth): Flow<List<Insight>> =
        dataStore.insightsEnabled.flatMapLatest { enabled ->
            if (!enabled) {
                flowOf(emptyList())
            } else {
                insightsFlow(month)
            }
        }

    private fun insightsFlow(month: YearMonth): Flow<List<Insight>> {
        val startDay = month.atDay(1).toEpochDay()
        val endDay = month.atEndOfMonth().toEpochDay()
        val prevStartDay = month.minusMonths(3).atDay(1).toEpochDay()

        val inputs = combine(
            database.budgetDao().observeByMonthWithCategory(month.year, month.monthValue),
            database.transactionDao()
                .observeSumByCategoryBetween(TransactionType.EXPENSE, startDay, endDay)
                .map { list -> list.associate { it.categoryId to it.total } },
            database.transactionDao()
                .observeExpenseSumsByCategoryMonth(prevStartDay, endDay),
            database.transactionDao().observeAllBetween(startDay, endDay).map { entities ->
                entities
                    .filter { it.type == TransactionType.EXPENSE }
                    .map {
                        MonthExpense(
                            id = it.id,
                            amountKopecks = it.amountKopecks,
                            note = it.note,
                            dateEpochDay = it.dateEpochDay
                        )
                    }
            },
            database.transactionDao()
                .observeExpenseStatsBetween(prevStartDay, startDay - 1)
                .map { stats ->
                    val s = stats.firstOrNull()
                    if (s != null && s.expenseCount > 0) {
                        s.expenseTotal / s.expenseCount
                    } else {
                        0L
                    }
                }
        ) { budgets, spent, monthSums, expenses, avg ->
            Inputs(budgets, spent, monthSums, expenses, avg)
        }

        return combine(
            inputs,
            database.categoryDao().observeActiveByType(CategoryType.EXPENSE)
        ) { input, categories ->
            val categoryInfo = categories.associate {
                it.id to CategoryInfo(it.name, it.color)
            }
            InsightsCalculator.build(
                month = month,
                budgets = input.budgets,
                categoryInfo = categoryInfo,
                spentByCategory = input.spentByCategory,
                categoryMonthSums = input.categoryMonthSums,
                monthExpenses = input.monthExpenses,
                avgExpenseKopecks = input.avgExpenseKopecks,
                today = LocalDate.now()
            )
        }
    }
}
