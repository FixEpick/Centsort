package com.centsort.app.data.repository

import androidx.room.withTransaction
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.SavingsGoalEntity
import com.centsort.app.data.repository.mapper.toDomain
import com.centsort.app.data.repository.mapper.toEntity
import com.centsort.app.domain.model.SavingsGoal
import com.centsort.app.domain.model.Transfer
import com.centsort.app.widget.WidgetUpdateBus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Финансовые цели. Если у цели привязан счёт — прогресс равен балансу счёта,
 * пополнение идёт через Transfer (не ломает статистику расходов).
 * Без счёта — виртуальная копилка, прогресс в savedKopecks.
 */
@Singleton
class SavingsGoalRepository @Inject constructor(
    private val database: CentsortDatabase,
    private val accountRepository: AccountRepository,
    private val transferRepository: TransferRepository
) {
    fun observeAll(): Flow<List<SavingsGoal>> = flow {
        database.savingsGoalDao().observeAll().collect { entities ->
            val goals = entities.map { entity ->
                val account = entity.accountId?.let { database.accountDao().getById(it) }
                entity.toDomain(
                    accountName = account?.name,
                    progressKopecks = progressOf(entity, account?.initialBalanceKopecks ?: 0L)
                )
            }
            emit(goals)
        }
    }

    suspend fun getById(id: String): SavingsGoal? {
        val entity = database.savingsGoalDao().getById(id) ?: return null
        val account = entity.accountId?.let { database.accountDao().getById(it) }
        return entity.toDomain(
            account?.name,
            progressOf(entity, account?.initialBalanceKopecks ?: 0L)
        )
    }

    /**
     * Прогресс цели: для привязанной к счёту — баланс счёта ПЛЮС виртуальная
     * часть (savedKopecks, накопленная пополнениями без счёта-источника);
     * для виртуальной копилки — savedKopecks.
     */
    private suspend fun progressOf(
        entity: SavingsGoalEntity,
        initialBalance: Long
    ): Long = if (entity.accountId != null) {
        accountRepository.calculateBalance(entity.accountId, initialBalance) + entity.savedKopecks
    } else {
        entity.savedKopecks
    }

    suspend fun upsert(goal: SavingsGoal): Result<SavingsGoal> {
        val trimmed = goal.name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("empty name"))
        if (goal.targetKopecks <= 0) {
            return Result.failure(IllegalArgumentException("target must be positive"))
        }
        return try {
            val now = System.currentTimeMillis()
            val existing = database.savingsGoalDao().getById(goal.id)
            val entity = if (existing != null) {
                existing.copy(
                    name = trimmed,
                    targetKopecks = goal.targetKopecks,
                    targetEpochDay = goal.targetEpochDay,
                    accountId = goal.accountId,
                    icon = goal.icon,
                    color = goal.color,
                    updatedAt = now
                )
            } else {
                goal.copy(name = trimmed).toEntity(createdAtTime = now)
            }
            if (existing != null) {
                database.savingsGoalDao().update(entity)
            } else {
                database.savingsGoalDao().insert(entity)
            }
            Result.success(goal.copy(name = trimmed))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun create(
        name: String,
        targetKopecks: Long,
        targetEpochDay: Long?,
        accountId: String?,
        icon: String,
        color: Long
    ): Result<SavingsGoal> {
        val goal = SavingsGoal(
            id = UUID.randomUUID().toString(),
            name = name,
            targetKopecks = targetKopecks,
            savedKopecks = 0L,
            targetEpochDay = targetEpochDay,
            accountId = accountId,
            accountName = null,
            icon = icon,
            color = color,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        return upsert(goal)
    }

    suspend fun delete(id: String): Result<Unit> = try {
        database.savingsGoalDao().getById(id)?.let { database.savingsGoalDao().delete(it) }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Пополнение цели. Если привязан счёт и выбран источник — создаётся Transfer
     * (не влияет на доходы/расходы). Иначе — виртуальное накопление savedKopecks.
     */
    suspend fun topUp(
        goalId: String,
        amountKopecks: Long,
        fromAccountId: String?
    ): Result<Unit> {
        if (amountKopecks <= 0) {
            return Result.failure(IllegalArgumentException("amount must be positive"))
        }
        return try {
            val entity = database.savingsGoalDao().getById(goalId)
                ?: return Result.failure(NoSuchElementException("goal not found"))
            if (entity.accountId != null && fromAccountId != null) {
                if (fromAccountId == entity.accountId) {
                    return Result.failure(
                        IllegalArgumentException("source and goal account must differ")
                    )
                }
                val now = System.currentTimeMillis()
                transferRepository.insert(
                    Transfer(
                        id = UUID.randomUUID().toString(),
                        fromAccountId = fromAccountId,
                        toAccountId = entity.accountId,
                        fromAccountName = "",
                        toAccountName = "",
                        amountKopecks = amountKopecks,
                        dateEpochDay = LocalDate.now().toEpochDay(),
                        note = "goal:$goalId",
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                database.withTransaction {
                    database.savingsGoalDao().update(
                        entity.copy(
                            savedKopecks = entity.savedKopecks + amountKopecks,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            WidgetUpdateBus.request()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Снятие средств с цели. Виртуальная копилка — уменьшение savedKopecks.
     * Цель со счётом: при выбранном счёте-получателе создаётся обратный
     * Transfer (не влияет на доходы/расходы), иначе уменьшается виртуальная
     * часть savedKopecks. [toAccountId] == null — вывод в «никуда»
     * (уменьшение накопленного).
     */
    suspend fun withdraw(
        goalId: String,
        amountKopecks: Long,
        toAccountId: String?
    ): Result<Unit> {
        if (amountKopecks <= 0) {
            return Result.failure(IllegalArgumentException("amount must be positive"))
        }
        return try {
            val entity = database.savingsGoalDao().getById(goalId)
                ?: return Result.failure(NoSuchElementException("goal not found"))
            val account = entity.accountId?.let { database.accountDao().getById(it) }
            val progress = progressOf(entity, account?.initialBalanceKopecks ?: 0L)
            if (amountKopecks > progress) {
                return Result.failure(IllegalArgumentException("insufficient funds"))
            }
            if (entity.accountId != null && toAccountId != null) {
                if (toAccountId == entity.accountId) {
                    return Result.failure(
                        IllegalArgumentException("source and goal account must differ")
                    )
                }
                val now = System.currentTimeMillis()
                transferRepository.insert(
                    Transfer(
                        id = UUID.randomUUID().toString(),
                        fromAccountId = entity.accountId,
                        toAccountId = toAccountId,
                        fromAccountName = "",
                        toAccountName = "",
                        amountKopecks = amountKopecks,
                        dateEpochDay = LocalDate.now().toEpochDay(),
                        note = "goal-withdraw:$goalId",
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                if (entity.savedKopecks < amountKopecks) {
                    return Result.failure(IllegalArgumentException("insufficient funds"))
                }
                database.withTransaction {
                    database.savingsGoalDao().update(
                        entity.copy(
                            savedKopecks = entity.savedKopecks - amountKopecks,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            WidgetUpdateBus.request()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
