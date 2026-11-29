package com.centsort.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.centsort.app.data.local.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

data class BudgetWithCategory(
    val id: String,
    val categoryId: String,
    val year: Int,
    val month: Int,
    val limitKopecks: Long,
    val notifyOnExceed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val categoryName: String,
    val categoryColor: Long
)

@Dao
interface BudgetDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(budget: BudgetEntity)

    @Update
    suspend fun update(budget: BudgetEntity)

    @Delete
    suspend fun delete(budget: BudgetEntity)

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND year = :year AND month = :month")
    suspend fun findByCategoryAndMonth(categoryId: String, year: Int, month: Int): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun getById(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE year = :year AND month = :month")
    fun observeByMonth(year: Int, month: Int): Flow<List<BudgetEntity>>

    @Query(
        "SELECT b.*, c.name AS categoryName, c.color AS categoryColor " +
            "FROM budgets b INNER JOIN categories c ON b.categoryId = c.id " +
            "WHERE b.year = :year AND b.month = :month"
    )
    fun observeByMonthWithCategory(year: Int, month: Int): Flow<List<BudgetWithCategory>>

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: String)

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}
