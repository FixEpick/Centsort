package com.centsort.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.entity.SavingsGoalEntity
import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.domain.model.AccountType
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.ReceiptSource
import com.centsort.app.data.local.model.ReceiptStatus
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class BackupImporter @Inject constructor(
    private val db: CentsortDatabase,
    private val dataStore: SettingsDataStore,
    @ApplicationContext private val context: Context
) {

    suspend fun parse(uri: Uri): Result<ImportPreview> = withContext(Dispatchers.IO) {
        try {
            val archive = readArchive(uri)
            val preview = buildPreview(archive)
            Result.success(preview)
        } catch (e: ImportException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun apply(uri: Uri, mode: ImportMode): Result<ImportResult> =
        withContext(Dispatchers.IO) {
            try {
                val archive = readArchive(uri)
                val result = db.withTransaction {
                    ensureDefaultAccountExists()
                    when (mode) {
                        ImportMode.REPLACE -> applyReplace(archive)
                        ImportMode.MERGE -> applyMerge(archive)
                    }
                }
                if (result.errors.isNotEmpty()) {
                    writeErrorsFile(result.errors)
                }
                if (mode == ImportMode.REPLACE) {
                    dataStore.setLastBackupAt(System.currentTimeMillis())
                }
                Result.success(result)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun ensureDefaultAccountExists() {
        val existing = db.accountDao().getById(CentsortDatabase.DEFAULT_ACCOUNT_ID)
        if (existing == null) {
            val now = System.currentTimeMillis()
            db.accountDao().insert(
                AccountEntity(
                    id = CentsortDatabase.DEFAULT_ACCOUNT_ID,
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
    }

    // ── Archive reading ──────────────────────────────────────────────

    private class ParsedArchive(
        val meta: BackupMeta,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val receipts: List<ReceiptEntity>,
        val lineItems: List<LineItemEntity>,
        val budgets: List<BudgetEntity>,
        val accounts: List<AccountEntity>,
        val transfers: List<TransferEntity>,
        val recurring: List<RecurringPaymentEntity>,
        val goals: List<SavingsGoalEntity>,
        val errors: List<ImportError>
    )

    private fun readArchive(uri: Uri): ParsedArchive {
        val entries = mutableMapOf<String, String>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val text = zip.readBytes().toString(Charsets.UTF_8)
                        entries[entry.name] = text
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: throw ImportException.NotAZip()

        if (entries.isEmpty()) throw ImportException.EmptyArchive()

        val metaText = entries[BackupFormat.FILE_META]
            ?: throw ImportException.BadHeader(BackupFormat.FILE_META)
        val meta = parseMeta(metaText)
        if (meta.schemaVersion !in 1..5) {
            throw ImportException.UnsupportedSchema(meta.schemaVersion)
        }

        val errors = mutableListOf<ImportError>()

        val categories = parseCategories(entries[BackupFormat.FILE_CATEGORIES], errors)
        val receipts = parseReceipts(entries[BackupFormat.FILE_RECEIPTS], errors)
        val transactions = parseTransactions(entries[BackupFormat.FILE_TRANSACTIONS], errors)
        val lineItems = parseLineItems(entries[BackupFormat.FILE_LINE_ITEMS], errors)
        val budgets = parseBudgets(entries[BackupFormat.FILE_BUDGETS], errors)
        val accounts = parseAccounts(entries[BackupFormat.FILE_ACCOUNTS], errors)
        val transfers = parseTransfers(entries[BackupFormat.FILE_TRANSFERS], errors)
        val recurring = parseRecurring(entries[BackupFormat.FILE_RECURRING], errors)
        val goals = parseGoals(entries[BackupFormat.FILE_GOALS], errors)

        return ParsedArchive(meta, categories, transactions, receipts, lineItems, budgets, accounts, transfers, recurring, goals, errors)
    }

    private fun parseMeta(text: String): BackupMeta {
        fun extract(key: String): String? {
            val regex = "\"$key\"\\s*:\\s*(\"[^\"]*\"|\\d+|\\{[^}]*\\})".toRegex()
            return regex.find(text)?.groupValues?.get(1)
        }
        val schemaVersion = extract("schema_version")?.trim('"')?.toIntOrNull() ?: -1
        val appVersion = extract("app_version")?.trim('"') ?: ""
        val exportedAt = extract("exported_at")?.toLongOrNull() ?: 0L
        val counts = mutableMapOf<String, Int>()
        val countsBlock = extract("counts") ?: ""
        "\"(\\w+)\"\\s*:\\s*(\\d+)".toRegex().findAll(countsBlock).forEach {
            counts[it.groupValues[1]] = it.groupValues[2].toInt()
        }
        return BackupMeta(schemaVersion, appVersion, exportedAt, counts)
    }

    private fun csvRows(
        file: String,
        expectedHeader: String,
        content: String?,
        errors: MutableList<ImportError>,
        optional: Boolean = false,
        altHeader: String? = null
    ): List<List<String>> {
        if (content == null) {
            if (!optional) {
                errors.add(ImportError(file, 0, "missing file"))
            }
            return emptyList()
        }
        val lines = CsvUtil.readAllLines(content.reader().buffered())
        val header = lines.firstOrNull()?.joinToString(";")
        if (lines.isEmpty() || (header != expectedHeader && header != altHeader)) {
            throw ImportException.BadHeader(file)
        }
        return lines.drop(1)
    }

    private fun parseCategories(
        content: String?,
        errors: MutableList<ImportError>
    ): List<CategoryEntity> {
        val rows = csvRows(BackupFormat.FILE_CATEGORIES, BackupFormat.HEADER_CATEGORIES, content, errors)
        val result = mutableListOf<CategoryEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 10) throw IllegalArgumentException("too few columns")
                result.add(
                    CategoryEntity(
                        id = cols[0],
                        name = cols[1],
                        type = CategoryType.valueOf(cols[2]),
                        icon = cols[3],
                        color = cols[4].toLong(),
                        sortOrder = cols[5].toInt(),
                        isArchived = cols[6] == "1",
                        isSystem = cols[7] == "1",
                        createdAt = cols[8].toLong(),
                        updatedAt = cols[9].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_CATEGORIES, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseReceipts(
        content: String?,
        errors: MutableList<ImportError>
    ): List<ReceiptEntity> {
        val rows = csvRows(BackupFormat.FILE_RECEIPTS, BackupFormat.HEADER_RECEIPTS, content, errors, optional = true)
        val result = mutableListOf<ReceiptEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 13) throw IllegalArgumentException("too few columns")
                result.add(
                    ReceiptEntity(
                        id = cols[0],
                        source = ReceiptSource.valueOf(cols[1]),
                        fn = cols[2].ifEmpty { null },
                        fd = cols[3].ifEmpty { null },
                        fp = cols[4].ifEmpty { null },
                        sellerName = cols[5].ifEmpty { null },
                        sellerInn = cols[6].ifEmpty { null },
                        totalKopecks = cols[7].ifEmpty { null }?.toLong(),
                        purchaseAt = cols[8].ifEmpty { null }?.toLong(),
                        rawJson = cols[9].ifEmpty { null },
                        status = ReceiptStatus.valueOf(cols[10]),
                        createdAt = cols[11].toLong(),
                        updatedAt = cols[12].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_RECEIPTS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseTransactions(
        content: String?,
        errors: MutableList<ImportError>
    ): List<TransactionEntity> {
        if (content == null) {
            errors.add(ImportError(BackupFormat.FILE_TRANSACTIONS, 0, "missing file"))
            return emptyList()
        }
        val lines = CsvUtil.readAllLines(content.reader().buffered())
        if (lines.isEmpty()) {
            throw ImportException.BadHeader(BackupFormat.FILE_TRANSACTIONS)
        }
        val header = lines[0].joinToString(";")
        val isV5 = header == BackupFormat.HEADER_TRANSACTIONS
        val isV4 = header == BackupFormat.HEADER_TRANSACTIONS_V4
        val isV1 = header == BackupFormat.HEADER_TRANSACTIONS_V4.replace(";account_id", "")
        if (!isV5 && !isV4 && !isV1) {
            throw ImportException.BadHeader(BackupFormat.FILE_TRANSACTIONS)
        }
        val rows = lines.drop(1)
        val result = mutableListOf<TransactionEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if ((isV5 || isV4) && cols.size >= 11) {
                    result.add(
                        TransactionEntity(
                            id = cols[0],
                            type = TransactionType.valueOf(cols[1]),
                            amountKopecks = cols[2].toLong(),
                            categoryId = cols[3],
                            dateEpochDay = cols[4].toLong(),
                            note = cols[5].ifEmpty { null },
                            source = TransactionSource.valueOf(cols[6]),
                            receiptId = cols[7].ifEmpty { null },
                            accountId = cols[8].ifEmpty { null } ?: CentsortDatabase.DEFAULT_ACCOUNT_ID,
                            authorName = if (isV5 && cols.size > 11) cols[11].ifEmpty { null } else null,
                            isDeleted = isV5 && cols.size > 12 && cols[12] == "1",
                            createdAt = cols[9].toLong(),
                            updatedAt = cols[10].toLong()
                        )
                    )
                } else if (cols.size >= 10) {
                    // v1 format (9 columns + id)
                    result.add(
                        TransactionEntity(
                            id = cols[0],
                            type = TransactionType.valueOf(cols[1]),
                            amountKopecks = cols[2].toLong(),
                            categoryId = cols[3],
                            dateEpochDay = cols[4].toLong(),
                            note = cols[5].ifEmpty { null },
                            source = TransactionSource.valueOf(cols[6]),
                            receiptId = cols[7].ifEmpty { null },
                            accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                            createdAt = cols[8].toLong(),
                            updatedAt = cols[9].toLong()
                        )
                    )
                } else {
                    throw IllegalArgumentException("too few columns")
                }
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_TRANSACTIONS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseLineItems(
        content: String?,
        errors: MutableList<ImportError>
    ): List<LineItemEntity> {
        val rows = csvRows(BackupFormat.FILE_LINE_ITEMS, BackupFormat.HEADER_LINE_ITEMS, content, errors, optional = true)
        val result = mutableListOf<LineItemEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 8) throw IllegalArgumentException("too few columns")
                result.add(
                    LineItemEntity(
                        id = cols[0],
                        receiptId = cols[1],
                        name = cols[2],
                        quantityX1000 = cols[3].toLong(),
                        priceKopecks = cols[4].toLong(),
                        totalKopecks = cols[5].toLong(),
                        categoryId = cols[6].ifEmpty { null },
                        sortOrder = cols[7].toInt()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_LINE_ITEMS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseBudgets(
        content: String?,
        errors: MutableList<ImportError>
    ): List<BudgetEntity> {
        val rows = csvRows(BackupFormat.FILE_BUDGETS, BackupFormat.HEADER_BUDGETS, content, errors, optional = true)
        val result = mutableListOf<BudgetEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 8) throw IllegalArgumentException("too few columns")
                result.add(
                    BudgetEntity(
                        id = cols[0],
                        categoryId = cols[1],
                        year = cols[2].toInt(),
                        month = cols[3].toInt(),
                        limitKopecks = cols[4].toLong(),
                        notifyOnExceed = cols[5] == "1",
                        createdAt = cols[6].toLong(),
                        updatedAt = cols[7].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_BUDGETS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseAccounts(
        content: String?,
        errors: MutableList<ImportError>
    ): List<AccountEntity> {
        val rows = csvRows(
            BackupFormat.FILE_ACCOUNTS, BackupFormat.HEADER_ACCOUNTS, content, errors,
            optional = true, altHeader = BackupFormat.HEADER_ACCOUNTS_V4
        )
        val result = mutableListOf<AccountEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 11) throw IllegalArgumentException("too few columns")
                result.add(
                    AccountEntity(
                        id = cols[0],
                        name = cols[1],
                        type = AccountType.valueOf(cols[2]),
                        initialBalanceKopecks = cols[3].toLong(),
                        color = cols[4].toLong(),
                        icon = cols[5],
                        sortOrder = cols[6].toInt(),
                        isArchived = cols[7] == "1",
                        isSystem = cols[8] == "1",
                        isShared = cols.size <= 11 || cols[11] != "0",
                        createdAt = cols[9].toLong(),
                        updatedAt = cols[10].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_ACCOUNTS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseTransfers(
        content: String?,
        errors: MutableList<ImportError>
    ): List<TransferEntity> {
        val rows = csvRows(BackupFormat.FILE_TRANSFERS, BackupFormat.HEADER_TRANSFERS, content, errors, optional = true)
        val result = mutableListOf<TransferEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 8) throw IllegalArgumentException("too few columns")
                result.add(
                    TransferEntity(
                        id = cols[0],
                        fromAccountId = cols[1],
                        toAccountId = cols[2],
                        amountKopecks = cols[3].toLong(),
                        dateEpochDay = cols[4].toLong(),
                        note = cols[5].ifEmpty { null },
                        createdAt = cols[6].toLong(),
                        updatedAt = cols[7].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_TRANSFERS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseRecurring(
        content: String?,
        errors: MutableList<ImportError>
    ): List<RecurringPaymentEntity> {
        // Опциональный файл: старые бэкапы v1/v2 его не содержат
        val rows = csvRows(BackupFormat.FILE_RECURRING, BackupFormat.HEADER_RECURRING, content, errors, optional = true)
        val result = mutableListOf<RecurringPaymentEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 14) throw IllegalArgumentException("too few columns")
                result.add(
                    RecurringPaymentEntity(
                        id = cols[0],
                        title = cols[1],
                        type = TransactionType.valueOf(cols[2]),
                        amountKopecks = cols[3].toLong(),
                        accountId = cols[4],
                        categoryId = cols[5],
                        note = cols[6].ifEmpty { null },
                        frequency = RecurringFrequency.valueOf(cols[7]),
                        dayOfMonth = cols[8].ifEmpty { null }?.toInt(),
                        nextRunEpochDay = cols[9].toLong(),
                        autoCreate = cols[10] == "1",
                        isActive = cols[11] == "1",
                        createdAt = cols[12].toLong(),
                        updatedAt = cols[13].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_RECURRING, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    private fun parseGoals(
        content: String?,
        errors: MutableList<ImportError>
    ): List<SavingsGoalEntity> {
        // Опциональный файл: бэкапы до schema v4 его не содержат
        val rows = csvRows(BackupFormat.FILE_GOALS, BackupFormat.HEADER_GOALS, content, errors, optional = true)
        val result = mutableListOf<SavingsGoalEntity>()
        rows.forEachIndexed { idx, cols ->
            val line = idx + 2
            try {
                if (cols.size < 10) throw IllegalArgumentException("too few columns")
                result.add(
                    SavingsGoalEntity(
                        id = cols[0],
                        name = cols[1],
                        targetKopecks = cols[2].toLong(),
                        savedKopecks = cols[3].toLong(),
                        targetEpochDay = cols[4].ifEmpty { null }?.toLong(),
                        accountId = cols[5].ifEmpty { null },
                        icon = cols[6],
                        color = cols[7].toLong(),
                        createdAt = cols[8].toLong(),
                        updatedAt = cols[9].toLong()
                    )
                )
            } catch (e: Exception) {
                errors.add(ImportError(BackupFormat.FILE_GOALS, line, e.message ?: "parse error"))
            }
        }
        return result
    }

    // ── Preview ──────────────────────────────────────────────────────

    private suspend fun buildPreview(archive: ParsedArchive): ImportPreview {
        val existingCategoryIds = db.categoryDao().getAll().map { it.id }.toSet()
        val existingTransactionIds = db.transactionDao().getAll().map { it.id }.toSet()
        val existingReceiptIds = db.receiptDao().getAll().map { it.id }.toSet()
        val existingLineItemIds = db.lineItemDao().getAll().map { it.id }.toSet()
        val existingBudgetIds = db.budgetDao().getAll().map { it.id }.toSet()
        val existingAccountIds = db.accountDao().getAll().map { it.id }.toSet()
        val existingTransferIds = db.transferDao().getAll().map { it.id }.toSet()
        val existingRecurringIds = db.recurringPaymentDao().getAll().map { it.id }.toSet()
        val existingGoalIds = db.savingsGoalDao().getAll().map { it.id }.toSet()

        fun countTable(
            file: String,
            parsedCount: Int,
            existing: Set<String>,
            ids: List<String>
        ): TablePreview {
            val errRows = archive.errors.count { it.file == file }
            val newRows = ids.count { it !in existing }
            val dupRows = parsedCount - errRows - newRows
            return TablePreview(newRows, dupRows, errRows)
        }

        val counts = mapOf(
            "categories" to countTable(BackupFormat.FILE_CATEGORIES, archive.categories.size, existingCategoryIds, archive.categories.map { it.id }),
            "transactions" to countTable(BackupFormat.FILE_TRANSACTIONS, archive.transactions.size, existingTransactionIds, archive.transactions.map { it.id }),
            "receipts" to countTable(BackupFormat.FILE_RECEIPTS, archive.receipts.size, existingReceiptIds, archive.receipts.map { it.id }),
            "line_items" to countTable(BackupFormat.FILE_LINE_ITEMS, archive.lineItems.size, existingLineItemIds, archive.lineItems.map { it.id }),
            "budgets" to countTable(BackupFormat.FILE_BUDGETS, archive.budgets.size, existingBudgetIds, archive.budgets.map { it.id }),
            "accounts" to countTable(BackupFormat.FILE_ACCOUNTS, archive.accounts.size, existingAccountIds, archive.accounts.map { it.id }),
            "transfers" to countTable(BackupFormat.FILE_TRANSFERS, archive.transfers.size, existingTransferIds, archive.transfers.map { it.id }),
            "recurring_payments" to countTable(BackupFormat.FILE_RECURRING, archive.recurring.size, existingRecurringIds, archive.recurring.map { it.id }),
            "savings_goals" to countTable(BackupFormat.FILE_GOALS, archive.goals.size, existingGoalIds, archive.goals.map { it.id })
        )

        return ImportPreview(archive.meta, counts, archive.errors)
    }

    // ── Apply ────────────────────────────────────────────────────────

    private suspend fun applyReplace(archive: ParsedArchive): ImportResult {
        db.lineItemDao().deleteAll()
        db.transactionDao().deleteAll()
        db.receiptDao().deleteAll()
        db.budgetDao().deleteAll()
        db.transferDao().deleteAll()
        db.recurringPaymentDao().deleteAll()
        db.savingsGoalDao().deleteAll()
        db.accountDao().deleteAll()
        db.categoryDao().deleteAll()

        if (archive.accounts.isNotEmpty()) {
            db.accountDao().insertAll(archive.accounts)
        }
        ensureDefaultAccountExists()

        db.categoryDao().insertAll(archive.categories)
        db.receiptDao().insertAll(archive.receipts)
        db.transactionDao().insertAll(archive.transactions)
        db.lineItemDao().insertAll(archive.lineItems)
        db.budgetDao().insertAll(archive.budgets)
        if (archive.transfers.isNotEmpty()) {
            db.transferDao().insertAll(archive.transfers)
        }
        if (archive.recurring.isNotEmpty()) {
            db.recurringPaymentDao().insertAll(archive.recurring)
        }
        if (archive.goals.isNotEmpty()) {
            db.savingsGoalDao().insertAll(archive.goals)
        }

        return ImportResult(
            inserted = mapOf(
                "categories" to archive.categories.size,
                "transactions" to archive.transactions.size,
                "receipts" to archive.receipts.size,
                "line_items" to archive.lineItems.size,
                "budgets" to archive.budgets.size,
                "accounts" to archive.accounts.size,
                "transfers" to archive.transfers.size,
                "recurring_payments" to archive.recurring.size,
                "savings_goals" to archive.goals.size
            ),
            skipped = emptyMap(),
            errors = archive.errors,
            createdCategories = 0
        )
    }

    private suspend fun applyMerge(archive: ParsedArchive): ImportResult {
        val errors = archive.errors.toMutableList()
        val inserted = mutableMapOf(
            "categories" to 0, "transactions" to 0, "receipts" to 0,
            "line_items" to 0, "budgets" to 0, "accounts" to 0, "transfers" to 0,
            "recurring_payments" to 0, "savings_goals" to 0
        )
        val skipped = mutableMapOf(
            "categories" to 0, "transactions" to 0, "receipts" to 0,
            "line_items" to 0, "budgets" to 0, "accounts" to 0, "transfers" to 0,
            "recurring_payments" to 0, "savings_goals" to 0
        )

        // Accounts
        val existingAccounts = db.accountDao().getAll()
        val existingAccountIds = existingAccounts.map { it.id }.toSet()
        val accountsToInsert = archive.accounts.filter { it.id !in existingAccountIds }
        skipped["accounts"] = archive.accounts.size - accountsToInsert.size
        if (accountsToInsert.isNotEmpty()) {
            db.accountDao().insertAll(accountsToInsert)
            inserted["accounts"] = accountsToInsert.size
        }

        // Categories
        val existingCategories = db.categoryDao().getAll()
        val existingCategoryIds = existingCategories.map { it.id }.toSet()
        val nameTypeToId = existingCategories.associate { (it.name to it.type) to it.id }
        val categoryIdMap = mutableMapOf<String, String>()
        val categoriesToInsert = mutableListOf<CategoryEntity>()
        var createdCategories = 0

        archive.categories.forEach { cat ->
            when {
                cat.id in existingCategoryIds -> {
                    skipped["categories"] = skipped.getValue("categories") + 1
                    categoryIdMap[cat.id] = cat.id
                }
                else -> {
                    val existingId = nameTypeToId[cat.name to cat.type]
                    if (existingId != null) {
                        categoryIdMap[cat.id] = existingId
                        skipped["categories"] = skipped.getValue("categories") + 1
                    } else {
                        categoriesToInsert.add(cat)
                        categoryIdMap[cat.id] = cat.id
                        createdCategories++
                    }
                }
            }
        }
        if (categoriesToInsert.isNotEmpty()) {
            db.categoryDao().insertAll(categoriesToInsert)
            inserted["categories"] = categoriesToInsert.size
        }

        fun remapCategoryId(id: String?): String? {
            if (id == null) return null
            return categoryIdMap[id] ?: id
        }

        suspend fun categoryExists(id: String?): Boolean {
            if (id == null) return true
            return categoryIdMap.containsKey(id) ||
                db.categoryDao().getById(id) != null
        }

        // Receipts
        val existingReceiptIds = db.receiptDao().getAll().map { it.id }.toSet()
        val receiptsToInsert = archive.receipts.filter { it.id !in existingReceiptIds }
        skipped["receipts"] = archive.receipts.size - receiptsToInsert.size
        if (receiptsToInsert.isNotEmpty()) {
            db.receiptDao().insertAll(receiptsToInsert)
            inserted["receipts"] = receiptsToInsert.size
        }

        // Transactions
        val existingTransactionIds = db.transactionDao().getAll().map { it.id }.toSet()
        val transactionsToInsert = mutableListOf<TransactionEntity>()
        archive.transactions.forEach { t ->
            if (t.id in existingTransactionIds) {
                skipped["transactions"] = skipped.getValue("transactions") + 1
            } else {
                val newCatId = remapCategoryId(t.categoryId)
                val validAccId = if (db.accountDao().getById(t.accountId) != null) t.accountId else CentsortDatabase.DEFAULT_ACCOUNT_ID
                if (categoryExists(newCatId)) {
                    transactionsToInsert.add(t.copy(categoryId = newCatId!!, accountId = validAccId))
                } else {
                    errors.add(
                        ImportError(BackupFormat.FILE_TRANSACTIONS, 0, "unknown category")
                    )
                }
            }
        }
        if (transactionsToInsert.isNotEmpty()) {
            db.transactionDao().insertAll(transactionsToInsert)
            inserted["transactions"] = transactionsToInsert.size
        }

        // Line items
        val existingLineItemIds = db.lineItemDao().getAll().map { it.id }.toSet()
        val lineItemsToInsert = mutableListOf<LineItemEntity>()
        archive.lineItems.forEach { li ->
            if (li.id in existingLineItemIds) {
                skipped["line_items"] = skipped.getValue("line_items") + 1
            } else {
                val newCatId = remapCategoryId(li.categoryId)
                if (categoryExists(newCatId)) {
                    lineItemsToInsert.add(li.copy(categoryId = newCatId))
                } else {
                    errors.add(
                        ImportError(BackupFormat.FILE_LINE_ITEMS, 0, "unknown category")
                    )
                }
            }
        }
        if (lineItemsToInsert.isNotEmpty()) {
            db.lineItemDao().insertAll(lineItemsToInsert)
            inserted["line_items"] = lineItemsToInsert.size
        }

        // Budgets
        val existingBudgetIds = db.budgetDao().getAll().map { it.id }.toSet()
        val budgetsToInsert = mutableListOf<BudgetEntity>()
        archive.budgets.forEach { b ->
            if (b.id in existingBudgetIds) {
                skipped["budgets"] = skipped.getValue("budgets") + 1
            } else {
                val newCatId = remapCategoryId(b.categoryId)
                if (categoryExists(newCatId)) {
                    budgetsToInsert.add(b.copy(categoryId = newCatId!!))
                } else {
                    errors.add(
                        ImportError(BackupFormat.FILE_BUDGETS, 0, "unknown category")
                    )
                }
            }
        }
        if (budgetsToInsert.isNotEmpty()) {
            db.budgetDao().insertAll(budgetsToInsert)
            inserted["budgets"] = budgetsToInsert.size
        }

        // Transfers
        val existingTransferIds = db.transferDao().getAll().map { it.id }.toSet()
        val transfersToInsert = archive.transfers.filter { tr ->
            tr.id !in existingTransferIds &&
                db.accountDao().getById(tr.fromAccountId) != null &&
                db.accountDao().getById(tr.toAccountId) != null
        }
        skipped["transfers"] = archive.transfers.size - transfersToInsert.size
        if (transfersToInsert.isNotEmpty()) {
            db.transferDao().insertAll(transfersToInsert)
            inserted["transfers"] = transfersToInsert.size
        }

        // Recurring payments: дедуп по id, ремаппинг category/account
        val existingRecurringIds = db.recurringPaymentDao().getAll().map { it.id }.toSet()
        val recurringToInsert = mutableListOf<RecurringPaymentEntity>()
        archive.recurring.forEach { r ->
            if (r.id in existingRecurringIds) {
                skipped["recurring_payments"] = skipped.getValue("recurring_payments") + 1
            } else {
                val newCatId = remapCategoryId(r.categoryId)
                val validAccId = if (db.accountDao().getById(r.accountId) != null) {
                    r.accountId
                } else {
                    CentsortDatabase.DEFAULT_ACCOUNT_ID
                }
                if (categoryExists(newCatId)) {
                    recurringToInsert.add(r.copy(categoryId = newCatId!!, accountId = validAccId))
                } else {
                    errors.add(
                        ImportError(BackupFormat.FILE_RECURRING, 0, "unknown category")
                    )
                }
            }
        }
        if (recurringToInsert.isNotEmpty()) {
            db.recurringPaymentDao().insertAll(recurringToInsert)
            inserted["recurring_payments"] = recurringToInsert.size
        }

        // Savings goals: дедуп по id, accountId валидируется (несуществующий → null)
        val existingGoalIds = db.savingsGoalDao().getAll().map { it.id }.toSet()
        val goalsToInsert = archive.goals.filter { g ->
            if (g.id in existingGoalIds) {
                skipped["savings_goals"] = skipped.getValue("savings_goals") + 1
                false
            } else {
                true
            }
        }.map { g ->
            g.copy(
                accountId = g.accountId?.takeIf { db.accountDao().getById(it) != null }
            )
        }
        if (goalsToInsert.isNotEmpty()) {
            db.savingsGoalDao().insertAll(goalsToInsert)
            inserted["savings_goals"] = goalsToInsert.size
        }

        return ImportResult(inserted, skipped, errors, createdCategories)
    }

    private fun writeErrorsFile(errors: List<ImportError>) {
        try {
            val dir = context.getExternalFilesDir(null) ?: return
            val file = java.io.File(dir, "import_errors_${System.currentTimeMillis()}.csv")
            BufferedWriter(OutputStreamWriter(file.outputStream(), Charsets.UTF_8)).use { w ->
                w.write(CsvUtil.BOM)
                w.write("file;line;reason")
                w.newLine()
                errors.forEach { e ->
                    w.write(CsvUtil.writeLine(listOf(e.file, e.line.toString(), e.reason)))
                }
            }
            pruneOldErrorFiles(dir)
        } catch (_: Exception) {
            // best effort
        }
    }

    /** Хранит только последние [MAX_ERROR_REPORTS] отчётов об ошибках импорта. */
    private fun pruneOldErrorFiles(dir: File) {
        try {
            dir.listFiles { f ->
                f.isFile && f.name.startsWith("import_errors_") && f.name.endsWith(".csv")
            }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MAX_ERROR_REPORTS)
                ?.forEach { it.delete() }
        } catch (_: Exception) {
            // best effort
        }
    }

    private companion object {
        const val MAX_ERROR_REPORTS = 3
    }
}
