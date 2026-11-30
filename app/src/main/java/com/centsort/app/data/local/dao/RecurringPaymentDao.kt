package com.centsort.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringPaymentDao {

    @Query("SELECT * FROM recurring_payments ORDER BY next_run_epoch_day ASC")
    fun observeAll(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments WHERE is_active = 1 AND next_run_epoch_day <= :todayEpochDay")
    suspend fun getDue(todayEpochDay: Long): List<RecurringPaymentEntity>

    @Query("SELECT * FROM recurring_payments WHERE is_active = 1")
    suspend fun getActive(): List<RecurringPaymentEntity>

    @Query("SELECT * FROM recurring_payments WHERE id = :id")
    suspend fun getById(id: String): RecurringPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecurringPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<RecurringPaymentEntity>)

    @Update
    suspend fun update(entity: RecurringPaymentEntity)

    @Query("DELETE FROM recurring_payments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM recurring_payments")
    suspend fun getAll(): List<RecurringPaymentEntity>

    @Query("DELETE FROM recurring_payments")
    suspend fun deleteAll()
}
