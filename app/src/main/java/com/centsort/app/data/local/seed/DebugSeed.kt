package com.centsort.app.data.local.seed

import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.AccountType
import java.time.LocalDate
import java.util.UUID

object DebugSeed {

    suspend fun seedIfEmpty(database: CentsortDatabase) {
        val now = System.currentTimeMillis()
        val defaultAccountId = CentsortDatabase.DEFAULT_ACCOUNT_ID
        if (database.accountDao().count() == 0) {
            database.accountDao().insert(
                AccountEntity(
                    id = defaultAccountId,
                    name = "Основной",
                    type = AccountType.CASH,
                    initialBalanceKopecks = 0L,
                    color = -16777216L,
                    icon = "wallet",
                    sortOrder = 0,
                    isArchived = false,
                    isSystem = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        if (database.categoryDao().count() != 0) return

        val categories = listOf(
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = "Продукты",
                type = CategoryType.EXPENSE,
                icon = "shopping_cart",
                color = 0xFF2E7D32,
                sortOrder = 0,
                isSystem = true,
                createdAt = now,
                updatedAt = now
            ),
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = "Транспорт",
                type = CategoryType.EXPENSE,
                icon = "place",
                color = 0xFF1565C0,
                sortOrder = 10,
                isSystem = true,
                createdAt = now,
                updatedAt = now
            ),
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = "Жильё",
                type = CategoryType.EXPENSE,
                icon = "home",
                color = 0xFFF57C00,
                sortOrder = 20,
                isSystem = true,
                createdAt = now,
                updatedAt = now
            ),
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = "Здоровье",
                type = CategoryType.EXPENSE,
                icon = "favorite",
                color = 0xFF6A1B9A,
                sortOrder = 30,
                isSystem = true,
                createdAt = now,
                updatedAt = now
            ),
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = "Зарплата",
                type = CategoryType.INCOME,
                icon = "work",
                color = 0xFFC2185B,
                sortOrder = 0,
                isSystem = true,
                createdAt = now,
                updatedAt = now
            ),
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = "Фриланс",
                type = CategoryType.INCOME,
                icon = "laptop",
                color = 0xFF00838F,
                sortOrder = 10,
                isSystem = true,
                createdAt = now,
                updatedAt = now
            )
        )
        categories.forEach { database.categoryDao().insert(it) }

        val productsId = categories[0].id
        val salaryId = categories[4].id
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
