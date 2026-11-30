package com.centsort.app.data.repository

import androidx.room.withTransaction
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.dao.CategorySum
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.mapper.toDomain
import com.centsort.app.data.repository.mapper.toEntity
import com.centsort.app.domain.model.Transaction
import com.centsort.app.widget.WidgetUpdateBus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class MonthlyTotals(
    val month: Int,
    val incomeKopecks: Long,
    val expenseKopecks: Long
)

@Singleton
class TransactionRepository @Inject constructor(
    private val database: CentsortDatabase,
    private val budgetAlertService: BudgetAlertService
) {
    fun observeBetween(startDay: Long, endDay: Long, accountId: String? = null): Flow<List<Transaction>> =
        database.transactionDao().observeBetweenWithCategory(startDay, endDay, accountId).map { list ->
            list.map { it.toDomain() }
        }

    suspend fun sumByTypeBetween(type: TransactionType, startDay: Long, endDay: Long, accountId: String? = null): Long =
        database.transactionDao().sumByTypeBetween(type, startDay, endDay, accountId) ?: 0L

    fun observeSumByCategoryBetween(
        type: TransactionType,
        startDay: Long,
        endDay: Long,
        accountId: String? = null
    ): Flow<List<CategorySum>> =
        database.transactionDao().observeSumByCategoryBetween(type, startDay, endDay, accountId)

    suspend fun insert(transaction: Transaction) {
        val accId = transaction.accountId.takeIf { it.isNotBlank() } ?: CentsortDatabase.DEFAULT_ACCOUNT_ID
        database.transactionDao().insert(transaction.toEntity().copy(accountId = accId))
        WidgetUpdateBus.request()
        if (transaction.type == TransactionType.EXPENSE) {
            runCatching {
                budgetAlertService.onExpense(
                    dateEpochDay = transaction.dateEpochDay,
                    categoryId = transaction.categoryId,
                    amountKopecks = transaction.amountKopecks
                )
            }
        }
    }

    suspend fun deleteById(id: String) {
        database.withTransaction {
            val entity = database.transactionDao().getById(id) ?: return@withTransaction
            database.transactionDao().delete(entity)
            entity.receiptId?.let { receiptId ->
                database.receiptDao().deleteById(receiptId)
            }
        }
        WidgetUpdateBus.request()
    }

    fun observeAllBetween(startDay: Long, endDay: Long, accountId: String? = null): Flow<List<Transaction>> =
        database.transactionDao().observeBetweenWithCategory(startDay, endDay, accountId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeYearlyTotalsByMonth(year: Int, accountId: String? = null): Flow<List<MonthlyTotals>> {
        val start = LocalDate.of(year, 1, 1).toEpochDay()
        val end = LocalDate.of(year, 12, 31).toEpochDay()
        return observeAllBetween(start, end, accountId).map { list ->
            val months = (1..12).associateWith { MonthlyTotals(it, 0L, 0L) }.toMutableMap()
            list.forEach { tx ->
                val m = LocalDate.ofEpochDay(tx.dateEpochDay).monthValue
                months[m] = months[m]!!.let {
                    when (tx.type) {
                        TransactionType.INCOME ->
                            it.copy(incomeKopecks = it.incomeKopecks + tx.amountKopecks)
                        TransactionType.EXPENSE ->
                            it.copy(expenseKopecks = it.expenseKopecks + tx.amountKopecks)
                    }
                }
            }
            months.values.toList()
        }
    }

    /** Возможный дубликат: та же дата+сумма+тип и похожая заметка (магазин). */
    suspend fun isPossibleDuplicate(
        dateEpochDay: Long,
        amountKopecks: Long,
        type: TransactionType,
        merchant: String?
    ): Boolean {
        val candidates = database.transactionDao()
            .findByDateAmountType(dateEpochDay, amountKopecks, type)
        if (candidates.isEmpty()) return false
        val m = merchant?.trim()?.lowercase()
        if (m.isNullOrEmpty()) return true
        return candidates.any { tx ->
            val n = tx.note?.trim()?.lowercase()
            n.isNullOrEmpty() || n.contains(m) || m.contains(n)
        }
    }

    /** Самая частая категория пользователя для этого магазина (заметки). */
    suspend fun findTopCategoryIdByNote(note: String): String? =
        database.transactionDao().findTopCategoryIdByNote(note.trim())

    /** Пакетная вставка операций одного скриншота истории банка. */
    suspend fun insertBatch(transactions: List<Transaction>) {
        if (transactions.isEmpty()) return
        database.withTransaction {
            database.transactionDao().insertAll(
                transactions.map { tx ->
                    tx.toEntity().copy(
                        accountId = tx.accountId.takeIf { it.isNotBlank() }
                            ?: CentsortDatabase.DEFAULT_ACCOUNT_ID
                    )
                }
            )
        }
        WidgetUpdateBus.request()
        transactions.filter { it.type == TransactionType.EXPENSE }
            .forEach { tx ->
                runCatching {
                    budgetAlertService.onExpense(
                        dateEpochDay = tx.dateEpochDay,
                        categoryId = tx.categoryId,
                        amountKopecks = tx.amountKopecks
                    )
                }
            }
    }

    suspend fun getById(id: String): Transaction? =
        database.transactionDao().getById(id)?.let { entity ->
            database.categoryDao().getById(entity.categoryId)?.let { category ->
                Transaction(
                    id = entity.id,
                    type = entity.type,
                    amountKopecks = entity.amountKopecks,
                    categoryId = entity.categoryId,
                    categoryName = category.name,
                    categoryColor = category.color,
                    categoryIcon = category.icon,
                    dateEpochDay = entity.dateEpochDay,
                    note = entity.note,
                    source = entity.source,
                    receiptId = entity.receiptId,
                    accountId = entity.accountId,
                    createdAt = entity.createdAt,
                    updatedAt = entity.updatedAt
                )
            }
        }
}
