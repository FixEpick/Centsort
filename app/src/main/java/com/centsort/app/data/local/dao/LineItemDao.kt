package com.centsort.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.centsort.app.data.local.entity.LineItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LineItemDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<LineItemEntity>)

    @Query("DELETE FROM line_items WHERE receiptId = :receiptId")
    suspend fun deleteByReceipt(receiptId: String)

    @Query("SELECT * FROM line_items WHERE receiptId = :receiptId ORDER BY sortOrder ASC")
    fun observeByReceipt(receiptId: String): Flow<List<LineItemEntity>>

    @Query("SELECT * FROM line_items")
    suspend fun getAll(): List<LineItemEntity>

    @Query("DELETE FROM line_items")
    suspend fun deleteAll()
}
