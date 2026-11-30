package com.centsort.app.data.local.seed

import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import java.time.LocalDate
import java.util.UUID

/**
 * Debug-only демо-данные (тестовые транзакции и бюджет).
 * Базовые счёт и категории сидит [DefaultDataSeed] во всех сборках.
 */
object DebugSeed {

    suspend fun seedIfEmpty(database: CentsortDatabase) {
        DefaultDataSeed.seedIfEmpty(database)

        val now = System.currentTimeMillis()
        val defaultAccountId = CentsortDatabase.DEFAULT_ACCOUNT_ID
        val productsId = database.categoryDao()
            .findIdByNameAndType("Продукты", CategoryType.EXPENSE)
            ?: return
        val salaryId = database.categoryDao()
            .findIdByNameAndType("Зарплата", CategoryType.INCOME)
            ?: return
        val today = LocalDate.now().toEpochDay()

        if (database.transactionDao().count() == 0) {
            database.transactionDao().insert(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = TransactionType.EXPENSE,
                    amountKopecks = 45000,
                    categoryId = productsId,
                    dateEpochDay = today,
                    note = null,
                    source = TransactionSource.MANUAL,
                    receiptId = null,
                    accountId = defaultAccountId,
                    createdAt = now,
                    updatedAt = now
                )
            )
            database.transactionDao().insert(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = TransactionType.INCOME,
                    amountKopecks = 12000000,
                    categoryId = salaryId,
                    dateEpochDay = today,
                    note = null,
                    source = TransactionSource.MANUAL,
                    receiptId = null,
                    accountId = defaultAccountId,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        val todayDate = LocalDate.now()
        val budgetExists = database.budgetDao()
            .findByCategoryAndMonth(productsId, todayDate.year, todayDate.monthValue) != null
        if (!budgetExists) {
            database.budgetDao().insert(
                BudgetEntity(
                    id = UUID.randomUUID().toString(),
                    categoryId = productsId,
                    year = todayDate.year,
                    month = todayDate.monthValue,
                    limitKopecks = 5000000,
                    notifyOnExceed = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }
}
