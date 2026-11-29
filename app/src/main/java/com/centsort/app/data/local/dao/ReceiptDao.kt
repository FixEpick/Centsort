package com.centsort.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.model.ReceiptStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceiptDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(receipt: ReceiptEntity)

    @Update
    suspend fun update(receipt: ReceiptEntity)

    @Query("SELECT * FROM receipts WHERE id = :id")
    suspend fun getById(id: String): ReceiptEntity?

    @Query("SELECT * FROM receipts WHERE fn = :fn AND fd = :fd AND fp = :fp LIMIT 1")
    suspend fun findByFdFp(fn: String?, fd: String?, fp: String?): ReceiptEntity?

    @Query("SELECT * FROM receipts WHERE status = :status ORDER BY createdAt DESC")
    fun observeByStatus(status: ReceiptStatus): Flow<List<ReceiptEntity>>

    @Query("DELETE FROM receipts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT categoryId FROM transactions WHERE receiptId IN (SELECT id FROM receipts WHERE fn = :fn) ORDER BY createdAt DESC LIMIT 1")
    suspend fun findLastCategoryIdByFn(fn: String?): String?

    @Query("SELECT t.categoryId FROM transactions t INNER JOIN receipts r ON t.receiptId = r.id WHERE r.sellerInn = :inn ORDER BY t.createdAt DESC LIMIT 1")
    suspend fun findLastCategoryIdBySellerInn(inn: String): String?

    @Query("SELECT t.categoryId FROM transactions t INNER JOIN receipts r ON t.receiptId = r.id WHERE r.sellerName = :name ORDER BY t.createdAt DESC LIMIT 1")
    suspend fun findLastCategoryIdBySellerName(name: String): String?

    @Query("SELECT * FROM receipts")
    suspend fun getAll(): List<ReceiptEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(receipts: List<ReceiptEntity>)

    @Query("DELETE FROM receipts")
    suspend fun deleteAll()
}
