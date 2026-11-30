package com.centsort.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import kotlinx.coroutines.flow.Flow

data class CategorySum(
    val categoryId: String,
    val total: Long
)

data class TransactionWithCategory(
    val id: String,
    val type: TransactionType,
    val amountKopecks: Long,
    val categoryId: String,
    val dateEpochDay: Long,
    val note: String?,
    val source: TransactionSource,
    val receiptId: String?,
    @ColumnInfo(name = "account_id")
    val accountId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val categoryName: String,
    val categoryColor: Long,
    val categoryIcon: String
)

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query(
        "SELECT * FROM transactions WHERE dateEpochDay BETWEEN :startDay AND :endDay " +
            "AND (:accountId IS NULL OR account_id = :accountId) " +
            "ORDER BY dateEpochDay DESC, createdAt DESC"
    )
    fun observeBetween(startDay: Long, endDay: Long, accountId: String? = null): Flow<List<TransactionEntity>>

    @Query(
        "SELECT SUM(amountKopecks) FROM transactions " +
            "WHERE type = :type AND dateEpochDay BETWEEN :startDay AND :endDay " +
            "AND (:accountId IS NULL OR account_id = :accountId)"
    )
    suspend fun sumByTypeBetween(type: TransactionType, startDay: Long, endDay: Long, accountId: String? = null): Long?

    @Query(
        "SELECT categoryId, COALESCE(SUM(amountKopecks), 0) AS total FROM transactions " +
            "WHERE type = :type AND dateEpochDay BETWEEN :startDay AND :endDay " +
            "AND (:accountId IS NULL OR account_id = :accountId) " +
            "GROUP BY categoryId"
    )
    fun observeSumByCategoryBetween(
        type: TransactionType,
        startDay: Long,
        endDay: Long,
        accountId: String? = null
    ): Flow<List<CategorySum>>

    @Query(
        "SELECT t.*, c.name AS categoryName, c.color AS categoryColor, c.icon AS categoryIcon " +
            "FROM transactions t INNER JOIN categories c ON t.categoryId = c.id " +
            "WHERE t.dateEpochDay BETWEEN :startDay AND :endDay " +
            "AND (:accountId IS NULL OR t.account_id = :accountId) " +
            "ORDER BY t.dateEpochDay DESC, t.createdAt DESC"
    )
    fun observeBetweenWithCategory(startDay: Long, endDay: Long, accountId: String? = null): Flow<List<TransactionWithCategory>>

    @Query(
        "SELECT COALESCE(SUM(amountKopecks), 0) FROM transactions " +
            "WHERE type = 'EXPENSE' AND categoryId = :categoryId " +
            "AND dateEpochDay BETWEEN :startDay AND :endDay"
    )
    suspend fun sumExpenseByCategoryBetween(
        categoryId: String,
        startDay: Long,
        endDay: Long
    ): Long

    @Query(
        "SELECT COALESCE(SUM(amountKopecks), 0) FROM transactions " +
            "WHERE type = 'EXPENSE' AND categoryId = :categoryId " +
            "AND dateEpochDay BETWEEN :startDay AND :endDay"
    )
    fun observeExpenseSumByCategoryBetween(
        categoryId: String,
        startDay: Long,
        endDay: Long
    ): Flow<Long>

    @Query(
        "SELECT COALESCE(SUM(amountKopecks), 0) FROM transactions " +
            "WHERE type = 'INCOME' AND account_id = :accountId"
    )
    suspend fun sumIncomeByAccount(accountId: String): Long

    @Query(
        "SELECT COALESCE(SUM(amountKopecks), 0) FROM transactions " +
            "WHERE type = 'EXPENSE' AND account_id = :accountId"
    )
    suspend fun sumExpenseByAccount(accountId: String): Long

    @Query("SELECT * FROM transactions WHERE dateEpochDay BETWEEN :startDay AND :endDay")
    fun observeAllBetween(startDay: Long, endDay: Long): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    /** Кандидаты на дубликат: та же дата + сумма + тип. */
    @Query(
        "SELECT * FROM transactions WHERE dateEpochDay = :day " +
            "AND amountKopecks = :amount AND type = :type"
    )
    suspend fun findByDateAmountType(
        day: Long,
        amount: Long,
        type: TransactionType
    ): List<TransactionEntity>

    /** Самая частая категория для транзакций с точно такой же заметкой (магазином). */
    @Query(
        "SELECT categoryId FROM transactions WHERE note = :note " +
            "GROUP BY categoryId ORDER BY COUNT(*) DESC LIMIT 1"
    )
    suspend fun findTopCategoryIdByNote(note: String): String?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
