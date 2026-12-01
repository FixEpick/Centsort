package com.centsort.app.data.repository

import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.repository.mapper.toDomain
import com.centsort.app.data.repository.mapper.toEntity
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.AccountType
import com.centsort.app.widget.WidgetUpdateBus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val database: CentsortDatabase
) {
    suspend fun calculateBalance(accountId: String, initialBalance: Long): Long {
        val income = database.transactionDao().sumIncomeByAccount(accountId)
        val expense = database.transactionDao().sumExpenseByAccount(accountId)
        val incTransfers = database.transferDao().sumIncomingForAccount(accountId)
        val outTransfers = database.transferDao().sumOutgoingForAccount(accountId)
        return initialBalance + income - expense + incTransfers - outTransfers
    }

    private suspend fun enrich(entity: AccountEntity): Account {
        val balance = calculateBalance(entity.id, entity.initialBalanceKopecks)
        return entity.toDomain(currentBalanceKopecks = balance)
    }

    fun observeAll(): Flow<List<Account>> = flow {
        database.accountDao().observeAll().collect { entities ->
            val accounts = entities.map { enrich(it) }
            emit(accounts)
        }
    }

    fun observeActive(): Flow<List<Account>> = flow {
        database.accountDao().observeActive().collect { entities ->
            val accounts = entities.map { enrich(it) }
            emit(accounts)
        }
    }

    suspend fun getById(id: String): Account? {
        val entity = database.accountDao().getById(id) ?: return null
        return enrich(entity)
    }

    suspend fun getDefaultAccount(): AccountEntity {
        return database.accountDao().getById(CentsortDatabase.DEFAULT_ACCOUNT_ID)
            ?: run {
                val defaultEntity = AccountEntity(
                    id = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                    name = "Основной",
                    type = AccountType.CASH,
                    initialBalanceKopecks = 0L,
                    color = -16777216L,
                    icon = "wallet",
                    sortOrder = 0,
                    isArchived = false,
                    isSystem = true,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                try {
                    database.accountDao().insert(defaultEntity)
                } catch (_: Exception) {}
                defaultEntity
            }
    }

    suspend fun create(
        name: String,
        type: AccountType,
        initialBalanceKopecks: Long,
        color: Long,
        icon: String,
        isShared: Boolean = true
    ): Result<Account> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("empty name"))
        return try {
            val now = System.currentTimeMillis()
            val accounts = database.accountDao().getAll()
            val maxSort = accounts.maxOfOrNull { it.sortOrder } ?: 0
            val account = Account(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                type = type,
                initialBalanceKopecks = initialBalanceKopecks,
                color = color,
                icon = icon,
                sortOrder = maxSort + 10,
                isArchived = false,
                isSystem = false,
                isShared = isShared,
                createdAt = now,
                updatedAt = now
            )
            database.accountDao().insert(account.toEntity(createdAtTime = now))
            WidgetUpdateBus.request()
            Result.success(enrich(account.toEntity(createdAtTime = now)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun update(account: Account): Result<Unit> {
        val trimmed = account.name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("empty name"))
        return try {
            val entity = database.accountDao().getById(account.id)
                ?: return Result.failure(NoSuchElementException("account not found"))
            database.accountDao().update(
                entity.copy(
                    name = trimmed,
                    type = account.type,
                    initialBalanceKopecks = account.initialBalanceKopecks,
                    color = account.color,
                    icon = account.icon,
                    isShared = account.isShared,
                    updatedAt = System.currentTimeMillis()
                )
            )
            WidgetUpdateBus.request()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun archive(id: String): Result<Unit> = setArchived(id, archived = true)

    suspend fun unarchive(id: String): Result<Unit> = setArchived(id, archived = false)

    private suspend fun setArchived(id: String, archived: Boolean): Result<Unit> {
        return try {
            val entity = database.accountDao().getById(id)
                ?: return Result.failure(NoSuchElementException("account not found"))
            if (entity.isSystem && archived) {
                return Result.failure(IllegalStateException("Cannot archive system account"))
            }
            database.accountDao().update(
                entity.copy(
                    isArchived = archived,
                    updatedAt = System.currentTimeMillis()
                )
            )
            WidgetUpdateBus.request()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
