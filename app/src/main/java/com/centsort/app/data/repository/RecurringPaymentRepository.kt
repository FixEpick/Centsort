package com.centsort.app.data.repository

import androidx.room.withTransaction
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.recurring.RecurringScheduler
import com.centsort.app.domain.model.RecurringPayment
import com.centsort.app.widget.WidgetUpdateBus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecurringPaymentRepository @Inject constructor(
    private val database: CentsortDatabase,
    private val budgetAlertService: BudgetAlertService
) {

    fun observeAll(): Flow<List<RecurringPayment>> =
        database.recurringPaymentDao().observeAll().map { list ->
            val accounts = database.accountDao().getAll().associateBy { it.id }
            val categories = database.categoryDao().getAll().associateBy { it.id }
            list.map { it.toDomain(accounts, categories) }
        }

    suspend fun getById(id: String): RecurringPaymentEntity? =
        database.recurringPaymentDao().getById(id)

    /** Активные регулярные платежи (для напоминаний). */
    suspend fun getActive(): List<RecurringPaymentEntity> =
        database.recurringPaymentDao().getActive()

    suspend fun save(entity: RecurringPaymentEntity) {
        database.recurringPaymentDao().insert(entity)
    }

    suspend fun update(entity: RecurringPaymentEntity) {
        database.recurringPaymentDao().update(entity)
    }

    suspend fun setActive(id: String, active: Boolean) {
        val entity = database.recurringPaymentDao().getById(id) ?: return
        database.recurringPaymentDao().update(
            entity.copy(isActive = active, updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun delete(id: String) {
        database.recurringPaymentDao().deleteById(id)
    }

    /**
     * Проводит все наступившие регулярные платежи.
     * Возвращает количество созданных транзакций.
     * Для auto_create=false только сдвигает расписание (напоминание — на стороне UI/worker).
     */
    suspend fun processDue(todayEpochDay: Long): Int {
        val due = database.recurringPaymentDao().getDue(todayEpochDay)
        if (due.isEmpty()) return 0
        var created = 0
        database.withTransaction {
            due.forEach { rule ->
                val dates = RecurringScheduler.dueDates(
                    rule.nextRunEpochDay, todayEpochDay, rule.frequency, rule.dayOfMonth
                )
                if (dates.isEmpty()) return@forEach
                val nextRun = RecurringScheduler.nextAfter(
                    dates, rule.frequency, rule.dayOfMonth
                ) ?: rule.nextRunEpochDay
                if (rule.autoCreate) {
                    val now = System.currentTimeMillis()
                    dates.forEach { day ->
                        database.transactionDao().insert(
                            TransactionEntity(
                                id = UUID.randomUUID().toString(),
                                type = rule.type,
                                amountKopecks = rule.amountKopecks,
                                categoryId = rule.categoryId,
                                dateEpochDay = day,
                                note = rule.note ?: rule.title,
                                source = TransactionSource.RECURRING,
                                receiptId = null,
                                accountId = rule.accountId,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        created++
                    }
                }
                database.recurringPaymentDao().update(
                    rule.copy(nextRunEpochDay = nextRun, updatedAt = System.currentTimeMillis())
                )
            }
        }
        if (created > 0) {
            WidgetUpdateBus.request()
            runCatching {
                due.filter { it.autoCreate && it.type == TransactionType.EXPENSE }
                    .forEach { rule ->
                        budgetAlertService.onExpense(
                            dateEpochDay = rule.nextRunEpochDay,
                            categoryId = rule.categoryId,
                            amountKopecks = rule.amountKopecks
                        )
                    }
            }
        }
        return created
    }

    /** Ручной запуск «Провести сейчас»: одна транзакция на next_run + сдвиг расписания. */
    suspend fun runNow(id: String): Boolean {
        val rule = database.recurringPaymentDao().getById(id) ?: return false
        val today = java.time.LocalDate.now().toEpochDay()
        val day = if (rule.nextRunEpochDay <= today) rule.nextRunEpochDay else today
        val now = System.currentTimeMillis()
        database.withTransaction {
            database.transactionDao().insert(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = rule.type,
                    amountKopecks = rule.amountKopecks,
                    categoryId = rule.categoryId,
                    dateEpochDay = day,
                    note = rule.note ?: rule.title,
                    source = TransactionSource.RECURRING,
                    receiptId = null,
                    accountId = rule.accountId,
                    createdAt = now,
                    updatedAt = now
                )
            )
            val nextRun = RecurringScheduler.advance(
                day, rule.frequency, rule.dayOfMonth
            )
            database.recurringPaymentDao().update(
                rule.copy(nextRunEpochDay = nextRun, updatedAt = now)
            )
        }
        WidgetUpdateBus.request()
        return true
    }

    private fun RecurringPaymentEntity.toDomain(
        accounts: Map<String, com.centsort.app.data.local.entity.AccountEntity>,
        categories: Map<String, com.centsort.app.data.local.entity.CategoryEntity>
    ) = RecurringPayment(
        id = id,
        title = title,
        type = type,
        amountKopecks = amountKopecks,
        accountId = accountId,
        accountName = accounts[accountId]?.name.orEmpty(),
        categoryId = categoryId,
        categoryName = categories[categoryId]?.name.orEmpty(),
        categoryColor = categories[categoryId]?.color ?: 0L,
        categoryIcon = categories[categoryId]?.icon.orEmpty(),
        note = note,
        frequency = frequency,
        dayOfMonth = dayOfMonth,
        nextRunEpochDay = nextRunEpochDay,
        autoCreate = autoCreate,
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
