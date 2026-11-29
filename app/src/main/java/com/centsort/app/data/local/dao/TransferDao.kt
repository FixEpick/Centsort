package com.centsort.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.centsort.app.data.local.entity.TransferEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transfer: TransferEntity)

    @Update
    suspend fun update(transfer: TransferEntity)

    @Delete
    suspend fun delete(transfer: TransferEntity)

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun getById(id: String): TransferEntity?

    @Query(
        "SELECT * FROM transfers WHERE date_epoch_day BETWEEN :startDay AND :endDay " +
            "AND (:accountId IS NULL OR from_account_id = :accountId OR to_account_id = :accountId) " +
            "ORDER BY date_epoch_day DESC, created_at DESC"
    )
    fun observeBetween(startDay: Long, endDay: Long, accountId: String? = null): Flow<List<TransferEntity>>

    @Query("SELECT COALESCE(SUM(amount_kopecks), 0) FROM transfers WHERE to_account_id = :accountId")
    suspend fun sumIncomingForAccount(accountId: String): Long

    @Query("SELECT COALESCE(SUM(amount_kopecks), 0) FROM transfers WHERE from_account_id = :accountId")
    suspend fun sumOutgoingForAccount(accountId: String): Long

    @Query("SELECT * FROM transfers")
    suspend fun getAll(): List<TransferEntity>

    @Query("SELECT COUNT(*) FROM transfers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(transfers: List<TransferEntity>)

    @Query("DELETE FROM transfers")
    suspend fun deleteAll()
}
