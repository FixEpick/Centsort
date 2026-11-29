package com.centsort.app.data.repository

import androidx.room.withTransaction
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.data.repository.mapper.toDomain
import com.centsort.app.data.repository.mapper.toEntity
import com.centsort.app.domain.model.Transfer
import com.centsort.app.widget.WidgetUpdateBus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferRepository @Inject constructor(
    private val database: CentsortDatabase
) {
    fun observeBetween(startDay: Long, endDay: Long, accountId: String? = null): Flow<List<Transfer>> = flow {
        database.transferDao().observeBetween(startDay, endDay, accountId).collect { entities ->
            val transfers = entities.map { entity ->
                val fromAcc = database.accountDao().getById(entity.fromAccountId)
                val toAcc = database.accountDao().getById(entity.toAccountId)
                entity.toDomain(
                    fromAccountName = fromAcc?.name ?: "",
                    toAccountName = toAcc?.name ?: ""
                )
            }
            emit(transfers)
        }
    }

    suspend fun create(
        fromAccountId: String,
        toAccountId: String,
        amountKopecks: Long,
        dateEpochDay: Long,
        note: String?
    ): Result<Transfer> {
        if (fromAccountId == toAccountId) {
            return Result.failure(IllegalArgumentException("Source and destination accounts must be different"))
        }
        if (amountKopecks <= 0) {
            return Result.failure(IllegalArgumentException("Transfer amount must be positive"))
        }
        return try {
            val now = System.currentTimeMillis()
            val transfer = Transfer(
                id = UUID.randomUUID().toString(),
                fromAccountId = fromAccountId,
                toAccountId = toAccountId,
                fromAccountName = "",
                toAccountName = "",
                amountKopecks = amountKopecks,
                dateEpochDay = dateEpochDay,
                note = note?.trim()?.takeIf { it.isNotBlank() },
                createdAt = now,
                updatedAt = now
            )
            database.withTransaction {
                database.transferDao().insert(transfer.toEntity(createdAtTime = now))
            }
            WidgetUpdateBus.request()
            val fromAcc = database.accountDao().getById(fromAccountId)
            val toAcc = database.accountDao().getById(toAccountId)
            Result.success(
                transfer.copy(
                    fromAccountName = fromAcc?.name ?: "",
                    toAccountName = toAcc?.name ?: ""
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun insert(transfer: Transfer) {
        database.transferDao().insert(transfer.toEntity())
        WidgetUpdateBus.request()
    }

    suspend fun deleteById(id: String): Result<Unit> {
        return try {
            database.withTransaction {
                database.transferDao().getById(id)?.let {
                    database.transferDao().delete(it)
                }
            }
            WidgetUpdateBus.request()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
