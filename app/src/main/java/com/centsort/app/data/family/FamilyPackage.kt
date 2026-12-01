package com.centsort.app.data.family

import com.centsort.app.data.backup.CsvUtil
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.entity.SavingsGoalEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.AccountType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Упаковка/распаковка семейного пакета: ZIP с CSV внутри,
 * снаружи — шифрование FamilyCrypto (AES-GCM).
 */
object FamilyPackage {

    const val FILE_META = "family_meta.json"
    const val FILE_ACCOUNTS = "accounts.csv"
    const val FILE_TRANSACTIONS = "transactions.csv"
    const val FILE_CATEGORIES = "categories.csv"
    const val FILE_RECURRING = "recurring_payments.csv"
    const val FILE_GOALS = "savings_goals.csv"
    const val FILE_TRANSFERS = "transfers.csv"

    const val HEADER_ACCOUNTS =
        "id;name;type;initial_balance_kopecks;color;icon;sort_order;is_archived;is_system;created_at;updated_at"
    const val HEADER_TRANSACTIONS =
        "id;type;amount_kopecks;category_id;date_epoch_day;note;source;receipt_id;account_id;author_name;is_deleted;created_at;updated_at"
    const val HEADER_CATEGORIES =
        "id;name;type;icon;color;sort_order;is_archived;is_system;created_at;updated_at"
    const val HEADER_RECURRING =
        "id;title;type;amount_kopecks;account_id;category_id;note;frequency;day_of_month;next_run_epoch_day;auto_create;is_active;created_at;updated_at"
    const val HEADER_GOALS =
        "id;name;target_kopecks;saved_kopecks;target_epoch_day;account_id;icon;color;created_at;updated_at"
    const val HEADER_TRANSFERS =
        "id;from_account_id;to_account_id;amount_kopecks;date_epoch_day;note;created_at;updated_at"

    const val FILE_PREFIX = "centsort_family_"
    const val FILE_SUFFIX = ".zip"

    data class Data(
        val author: String,
        val exportedAt: Long,
        val accounts: List<AccountEntity>,
        val transactions: List<TransactionEntity>,
        val categories: List<CategoryEntity>,
        val recurring: List<RecurringPaymentEntity>,
        val goals: List<SavingsGoalEntity>,
        val transfers: List<TransferEntity>
    )

    // ── Export ───────────────────────────────────────────────────────

    suspend fun build(db: CentsortDatabase, authorName: String): ByteArray {
        val sharedAccountIds = db.accountDao().getAll()
            .filter { it.isShared }
            .map { it.id }
            .toSet()

        val accounts = db.accountDao().getAll().filter { it.isShared }
        val transactions = db.transactionDao().getAll()
            .filter { it.accountId in sharedAccountIds }
        val categories = db.categoryDao().getAll()
        val recurring = db.recurringPaymentDao().getAll()
            .filter { it.accountId in sharedAccountIds }
        val goals = db.savingsGoalDao().getAll()
            .filter { it.accountId == null || it.accountId in sharedAccountIds }
        val transfers = db.transferDao().getAll()
            .filter { it.fromAccountId in sharedAccountIds && it.toAccountId in sharedAccountIds }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun csv(name: String, header: String, rows: List<List<String?>>) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(CsvUtil.BOM.toByteArray(Charsets.UTF_8))
                zip.write(header.toByteArray(Charsets.UTF_8))
                zip.write('\n'.code)
                rows.forEach { zip.write(CsvUtil.writeLine(it).toByteArray(Charsets.UTF_8)) }
                zip.closeEntry()
            }

            zip.putNextEntry(ZipEntry(FILE_META))
            zip.write(
                """{"author":"${escapeJson(authorName)}","exported_at":${System.currentTimeMillis()},"format":1}"""
                    .toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            csv(
                FILE_ACCOUNTS, HEADER_ACCOUNTS,
                accounts.map { a ->
                    listOf(
                        a.id, a.name, a.type.name, a.initialBalanceKopecks.toString(),
                        a.color.toString(), a.icon, a.sortOrder.toString(),
                        if (a.isArchived) "1" else "0", if (a.isSystem) "1" else "0",
                        a.createdAt.toString(), a.updatedAt.toString()
                    )
                }
            )
            csv(
                FILE_TRANSACTIONS, HEADER_TRANSACTIONS,
                transactions.map { t ->
                    listOf(
                        t.id, t.type.name, t.amountKopecks.toString(), t.categoryId,
                        t.dateEpochDay.toString(), t.note, t.source.name, t.receiptId,
                        t.accountId, t.authorName, if (t.isDeleted) "1" else "0",
                        t.createdAt.toString(), t.updatedAt.toString()
                    )
                }
            )
            csv(
                FILE_CATEGORIES, HEADER_CATEGORIES,
                categories.map { c ->
                    listOf(
                        c.id, c.name, c.type.name, c.icon, c.color.toString(),
                        c.sortOrder.toString(), if (c.isArchived) "1" else "0",
                        if (c.isSystem) "1" else "0",
                        c.createdAt.toString(), c.updatedAt.toString()
                    )
                }
            )
            csv(
                FILE_RECURRING, HEADER_RECURRING,
                recurring.map { r ->
                    listOf(
                        r.id, r.title, r.type.name, r.amountKopecks.toString(),
                        r.accountId, r.categoryId, r.note, r.frequency.name,
                        r.dayOfMonth?.toString(), r.nextRunEpochDay.toString(),
                        if (r.autoCreate) "1" else "0", if (r.isActive) "1" else "0",
                        r.createdAt.toString(), r.updatedAt.toString()
                    )
                }
            )
            csv(
                FILE_GOALS, HEADER_GOALS,
                goals.map { g ->
                    listOf(
                        g.id, g.name, g.targetKopecks.toString(),
                        g.savedKopecks.toString(), g.targetEpochDay?.toString(),
                        g.accountId, g.icon, g.color.toString(),
                        g.createdAt.toString(), g.updatedAt.toString()
                    )
                }
            )
            csv(
                FILE_TRANSFERS, HEADER_TRANSFERS,
                transfers.map { t ->
                    listOf(
                        t.id, t.fromAccountId, t.toAccountId,
                        t.amountKopecks.toString(), t.dateEpochDay.toString(),
                        t.note, t.createdAt.toString(), t.updatedAt.toString()
                    )
                }
            )
        }
        return baos.toByteArray()
    }

    // ── Import ───────────────────────────────────────────────────────

    fun parse(plainZip: ByteArray): Data {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(plainZip)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val meta = entries[FILE_META] ?: throw IllegalArgumentException("missing meta")
        val author = Regex("\"author\"\\s*:\\s*\"([^\"]*)\"").find(meta)
            ?.groupValues?.get(1) ?: ""
        val exportedAt = Regex("\"exported_at\"\\s*:\\s*(\\d+)").find(meta)
            ?.groupValues?.get(1)?.toLongOrNull() ?: 0L

        return Data(
            author = author,
            exportedAt = exportedAt,
            accounts = parseAccounts(entries[FILE_ACCOUNTS]),
            transactions = parseTransactions(entries[FILE_TRANSACTIONS]),
            categories = parseCategories(entries[FILE_CATEGORIES]),
            recurring = parseRecurring(entries[FILE_RECURRING]),
            goals = parseGoals(entries[FILE_GOALS]),
            transfers = parseTransfers(entries[FILE_TRANSFERS])
        )
    }

    private fun rows(content: String?, header: String, file: String): List<List<String>> {
        if (content == null) return emptyList()
        val lines = CsvUtil.readAllLines(content.reader().buffered())
        if (lines.isEmpty() || lines[0].joinToString(";") != header) {
            throw IllegalArgumentException("bad header: $file")
        }
        return lines.drop(1)
    }

    private fun parseAccounts(content: String?): List<AccountEntity> =
        rows(content, HEADER_ACCOUNTS, FILE_ACCOUNTS).mapNotNull { c ->
            runCatching {
                AccountEntity(
                    id = c[0], name = c[1], type = AccountType.valueOf(c[2]),
                    initialBalanceKopecks = c[3].toLong(), color = c[4].toLong(),
                    icon = c[5], sortOrder = c[6].toInt(),
                    isArchived = c[7] == "1", isSystem = c[8] == "1", isShared = true,
                    createdAt = c[9].toLong(), updatedAt = c[10].toLong()
                )
            }.getOrNull()
        }

    private fun parseTransactions(content: String?): List<TransactionEntity> =
        rows(content, HEADER_TRANSACTIONS, FILE_TRANSACTIONS).mapNotNull { c ->
            runCatching {
                TransactionEntity(
                    id = c[0], type = TransactionType.valueOf(c[1]),
                    amountKopecks = c[2].toLong(), categoryId = c[3],
                    dateEpochDay = c[4].toLong(), note = c[5].ifEmpty { null },
                    source = TransactionSource.valueOf(c[6]),
                    receiptId = c[7].ifEmpty { null }, accountId = c[8],
                    authorName = c[9].ifEmpty { null }, isDeleted = c[10] == "1",
                    createdAt = c[11].toLong(), updatedAt = c[12].toLong()
                )
            }.getOrNull()
        }

    private fun parseCategories(content: String?): List<CategoryEntity> =
        rows(content, HEADER_CATEGORIES, FILE_CATEGORIES).mapNotNull { c ->
            runCatching {
                CategoryEntity(
                    id = c[0], name = c[1], type = CategoryType.valueOf(c[2]),
                    icon = c[3], color = c[4].toLong(), sortOrder = c[5].toInt(),
                    isArchived = c[6] == "1", isSystem = c[7] == "1",
                    createdAt = c[8].toLong(), updatedAt = c[9].toLong()
                )
            }.getOrNull()
        }

    private fun parseRecurring(content: String?): List<RecurringPaymentEntity> =
        rows(content, HEADER_RECURRING, FILE_RECURRING).mapNotNull { c ->
            runCatching {
                RecurringPaymentEntity(
                    id = c[0], title = c[1], type = TransactionType.valueOf(c[2]),
                    amountKopecks = c[3].toLong(), accountId = c[4], categoryId = c[5],
                    note = c[6].ifEmpty { null }, frequency = RecurringFrequency.valueOf(c[7]),
                    dayOfMonth = c[8].ifEmpty { null }?.toInt(),
                    nextRunEpochDay = c[9].toLong(),
                    autoCreate = c[10] == "1", isActive = c[11] == "1",
                    createdAt = c[12].toLong(), updatedAt = c[13].toLong()
                )
            }.getOrNull()
        }

    private fun parseGoals(content: String?): List<SavingsGoalEntity> =
        rows(content, HEADER_GOALS, FILE_GOALS).mapNotNull { c ->
            runCatching {
                SavingsGoalEntity(
                    id = c[0], name = c[1], targetKopecks = c[2].toLong(),
                    savedKopecks = c[3].toLong(),
                    targetEpochDay = c[4].ifEmpty { null }?.toLong(),
                    accountId = c[5].ifEmpty { null }, icon = c[6], color = c[7].toLong(),
                    createdAt = c[8].toLong(), updatedAt = c[9].toLong()
                )
            }.getOrNull()
        }

    private fun parseTransfers(content: String?): List<TransferEntity> =
        rows(content, HEADER_TRANSFERS, FILE_TRANSFERS).mapNotNull { c ->
            runCatching {
                TransferEntity(
                    id = c[0], fromAccountId = c[1], toAccountId = c[2],
                    amountKopecks = c[3].toLong(), dateEpochDay = c[4].toLong(),
                    note = c[5].ifEmpty { null },
                    createdAt = c[6].toLong(), updatedAt = c[7].toLong()
                )
            }.getOrNull()
        }

    private fun escapeJson(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")
}
