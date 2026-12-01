package com.centsort.app.data.family

import androidx.room.withTransaction
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.widget.WidgetUpdateBus
import javax.inject.Inject
import javax.inject.Singleton

data class FamilyMergeReport(
    val accountsAdded: Int = 0,
    val accountsUpdated: Int = 0,
    val categoriesAdded: Int = 0,
    val transactionsAdded: Int = 0,
    val transactionsUpdated: Int = 0,
    val transactionsSkipped: Int = 0,
    val recurringAdded: Int = 0,
    val recurringUpdated: Int = 0,
    val goalsAdded: Int = 0,
    val goalsUpdated: Int = 0,
    val transfersAdded: Int = 0,
    val transfersUpdated: Int = 0
) {
    val totalChanges: Int
        get() = accountsAdded + accountsUpdated + categoriesAdded +
            transactionsAdded + transactionsUpdated +
            recurringAdded + recurringUpdated + goalsAdded + goalsUpdated +
            transfersAdded + transfersUpdated
}

/**
 * Движок семейной синхронизации: упаковка (FamilyPackage) и слияние
 * входящего пакета по правилу Last-Write-Wins (UUID + updated_at).
 * Чеки (receipts) не синхронизируются — receiptId обнуляется при слиянии.
 */
@Singleton
class FamilySyncEngine @Inject constructor(
    private val db: CentsortDatabase
) {

    suspend fun merge(data: FamilyPackage.Data): FamilyMergeReport =
        db.withTransaction {
            var report = FamilyMergeReport()

            // 1. Categories: LWW по id + склейка по name+type (без учёта регистра)
            val localCategories = db.categoryDao().getAll().toMutableList()
            val byId = localCategories.associateBy { it.id }.toMutableMap()
            val byNameType = localCategories
                .associateBy { it.name.lowercase() to it.type }
                .toMutableMap()
            val categoryIdMap = mutableMapOf<String, String>()

            data.categories.forEach { incoming ->
                val local = byId[incoming.id]
                if (local != null) {
                    if (incoming.updatedAt > local.updatedAt) {
                        db.categoryDao().update(incoming)
                        byId[incoming.id] = incoming
                        byNameType[incoming.name.lowercase() to incoming.type] = incoming
                    }
                    categoryIdMap[incoming.id] = incoming.id
                } else {
                    val twin = byNameType[incoming.name.lowercase() to incoming.type]
                    if (twin != null) {
                        // Склейка: входящая категория → существующая локальная
                        categoryIdMap[incoming.id] = twin.id
                    } else {
                        db.categoryDao().insert(incoming)
                        byId[incoming.id] = incoming
                        byNameType[incoming.name.lowercase() to incoming.type] = incoming
                        categoryIdMap[incoming.id] = incoming.id
                        report = report.copy(categoriesAdded = report.categoriesAdded + 1)
                    }
                }
            }

            // 2. Accounts: только is_shared, LWW по id
            val localAccounts = db.accountDao().getAll().associateBy { it.id }.toMutableMap()
            data.accounts.forEach { incoming ->
                val shared = incoming.copy(isShared = true)
                val local = localAccounts[shared.id]
                if (local == null) {
                    db.accountDao().insert(shared)
                    localAccounts[shared.id] = shared
                    report = report.copy(accountsAdded = report.accountsAdded + 1)
                } else if (shared.updatedAt > local.updatedAt) {
                    db.accountDao().update(shared)
                    localAccounts[shared.id] = shared
                    report = report.copy(accountsUpdated = report.accountsUpdated + 1)
                }
            }
            val sharedAccountIds = localAccounts.values
                .filter { it.isShared }
                .map { it.id }
                .toSet()

            // 3. Transactions: только по общим счетам, LWW, receiptId → null
            data.transactions.forEach { incoming ->
                if (incoming.accountId !in sharedAccountIds) {
                    report = report.copy(transactionsSkipped = report.transactionsSkipped + 1)
                    return@forEach
                }
                val mappedCategoryId = categoryIdMap[incoming.categoryId]
                    ?: if (byId.containsKey(incoming.categoryId)) incoming.categoryId
                    else {
                        report = report.copy(transactionsSkipped = report.transactionsSkipped + 1)
                        return@forEach
                    }
                val entity = incoming.copy(
                    categoryId = mappedCategoryId,
                    receiptId = null
                )
                val local = db.transactionDao().getById(entity.id)
                if (local == null) {
                    db.transactionDao().insert(entity)
                    report = report.copy(transactionsAdded = report.transactionsAdded + 1)
                } else if (entity.updatedAt > local.updatedAt) {
                    db.transactionDao().update(entity)
                    report = report.copy(transactionsUpdated = report.transactionsUpdated + 1)
                }
            }

            // 4. Recurring payments: LWW, ремаппинг category/account
            data.recurring.forEach { incoming ->
                val accountOk = incoming.accountId in sharedAccountIds
                val mappedCategoryId = categoryIdMap[incoming.categoryId]
                    ?: if (byId.containsKey(incoming.categoryId)) incoming.categoryId else null
                if (!accountOk || mappedCategoryId == null) return@forEach
                val entity = incoming.copy(categoryId = mappedCategoryId)
                val local = db.recurringPaymentDao().getById(entity.id)
                if (local == null) {
                    db.recurringPaymentDao().insert(entity)
                    report = report.copy(recurringAdded = report.recurringAdded + 1)
                } else if (entity.updatedAt > local.updatedAt) {
                    db.recurringPaymentDao().update(entity)
                    report = report.copy(recurringUpdated = report.recurringUpdated + 1)
                }
            }

            // 5. Savings goals: LWW, accountId → null если счёт не общий/неизвестен
            data.goals.forEach { incoming ->
                val mappedAccountId = incoming.accountId
                    ?.takeIf { it in sharedAccountIds }
                val entity = incoming.copy(accountId = mappedAccountId)
                val local = db.savingsGoalDao().getById(entity.id)
                if (local == null) {
                    db.savingsGoalDao().insert(entity)
                    report = report.copy(goalsAdded = report.goalsAdded + 1)
                } else if (entity.updatedAt > local.updatedAt) {
                    db.savingsGoalDao().update(entity)
                    report = report.copy(goalsUpdated = report.goalsUpdated + 1)
                }
            }

            // 6. Transfers: оба счёта должны быть общими, LWW по id
            data.transfers.forEach { incoming ->
                if (incoming.fromAccountId !in sharedAccountIds ||
                    incoming.toAccountId !in sharedAccountIds
                ) return@forEach
                val local = db.transferDao().getById(incoming.id)
                if (local == null) {
                    db.transferDao().insert(incoming)
                    report = report.copy(transfersAdded = report.transfersAdded + 1)
                } else if (incoming.updatedAt > local.updatedAt) {
                    db.transferDao().update(incoming)
                    report = report.copy(transfersUpdated = report.transfersUpdated + 1)
                }
            }

            if (report.totalChanges > 0) WidgetUpdateBus.request()
            report
        }
}
