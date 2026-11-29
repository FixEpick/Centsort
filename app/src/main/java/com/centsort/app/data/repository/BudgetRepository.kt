package com.centsort.app.data.repository

import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.repository.mapper.toDomain
import com.centsort.app.domain.model.Budget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BudgetRepository @Inject constructor(
    private val database: CentsortDatabase
) {
    fun observeByMonth(year: Int, month: Int): Flow<List<Budget>> =
        database.budgetDao().observeByMonthWithCategory(year, month).map { list ->
            list.map { it.toDomain() }
        }

    suspend fun getByCategoryAndMonth(
        categoryId: String,
        year: Int,
        month: Int
    ): BudgetEntity? = database.budgetDao().findByCategoryAndMonth(categoryId, year, month)

    suspend fun upsert(
        categoryId: String,
        year: Int,
        month: Int,
        limitKopecks: Long,
        notifyOnExceed: Boolean
    ): Result<Unit> {
        return try {
            withContext(Dispatchers.IO) {
                val existing = database.budgetDao()
                    .findByCategoryAndMonth(categoryId, year, month)
                val now = System.currentTimeMillis()
                if (existing != null) {
                    database.budgetDao().update(
                        existing.copy(
                            limitKopecks = limitKopecks,
                            notifyOnExceed = notifyOnExceed,
                            updatedAt = now
                        )
                    )
                } else {
                    database.budgetDao().insert(
                        BudgetEntity(
                            id = UUID.randomUUID().toString(),
                            categoryId = categoryId,
                            year = year,
                            month = month,
                            limitKopecks = limitKopecks,
                            notifyOnExceed = notifyOnExceed,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteById(id: String): Result<Unit> {
        return try {
            withContext(Dispatchers.IO) {
                database.budgetDao().getById(id)?.let { database.budgetDao().delete(it) }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSpentByCategory(categoryId: String, year: Int, month: Int): Long {
        val startDay = java.time.YearMonth.of(year, month).atDay(1).toEpochDay()
        val endDay = java.time.YearMonth.of(year, month).atEndOfMonth().toEpochDay()
        return database.transactionDao()
            .sumExpenseByCategoryBetween(categoryId, startDay, endDay)
    }

    fun observeSpentByCategory(
        categoryId: String,
        year: Int,
        month: Int
    ): Flow<Long> {
        val startDay = java.time.YearMonth.of(year, month).atDay(1).toEpochDay()
        val endDay = java.time.YearMonth.of(year, month).atEndOfMonth().toEpochDay()
        return database.transactionDao()
            .observeExpenseSumByCategoryBetween(categoryId, startDay, endDay)
    }
}
