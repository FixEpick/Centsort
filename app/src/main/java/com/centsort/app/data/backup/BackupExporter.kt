package com.centsort.app.data.backup

import android.content.Context
import android.net.Uri
import com.centsort.app.BuildConfig
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class BackupExporter @Inject constructor(
    private val db: CentsortDatabase,
    private val dataStore: SettingsDataStore,
    @ApplicationContext private val context: Context
) {

    suspend fun exportTo(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val categories = db.categoryDao().getAll()
            val transactions = db.transactionDao().getAll()
            val receipts = db.receiptDao().getAll()
            val lineItems = db.lineItemDao().getAll()
            val budgets = db.budgetDao().getAll()
            val accounts = db.accountDao().getAll()
            val transfers = db.transferDao().getAll()
            val recurring = db.recurringPaymentDao().getAll()
            val goals = db.savingsGoalDao().getAll()

            val meta = BackupMeta(
                schemaVersion = 5,
                appVersion = BuildConfig.VERSION_NAME ?: "",
                exportedAt = System.currentTimeMillis(),
                counts = mapOf(
                    "categories" to categories.size,
                    "transactions" to transactions.size,
                    "receipts" to receipts.size,
                    "line_items" to lineItems.size,
                    "budgets" to budgets.size,
                    "accounts" to accounts.size,
                    "transfers" to transfers.size,
                    "recurring_payments" to recurring.size,
                    "savings_goals" to goals.size
                )
            )

            context.contentResolver.openOutputStream(uri)?.use { output ->
                ZipOutputStream(output.buffered()).use { zip ->
                    writeCsv(
                        zip,
                        BackupFormat.FILE_CATEGORIES,
                        BackupFormat.HEADER_CATEGORIES,
                        categories.map { c ->
                            listOf(
                                c.id, c.name, c.type.name, c.icon, c.color.toString(),
                                c.sortOrder.toString(),
                                if (c.isArchived) "1" else "0",
                                if (c.isSystem) "1" else "0",
                                c.createdAt.toString(), c.updatedAt.toString()
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_TRANSACTIONS,
                        BackupFormat.HEADER_TRANSACTIONS,
                        transactions.map { t ->
                            listOf(
                                t.id, t.type.name, t.amountKopecks.toString(), t.categoryId,
                                t.dateEpochDay.toString(), t.note, t.source.name, t.receiptId,
                                t.accountId,
                                t.createdAt.toString(), t.updatedAt.toString(),
                                t.authorName, if (t.isDeleted) "1" else "0"
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_RECEIPTS,
                        BackupFormat.HEADER_RECEIPTS,
                        receipts.map { r ->
                            listOf(
                                r.id, r.source.name, r.fn, r.fd, r.fp, r.sellerName,
                                r.sellerInn, r.totalKopecks?.toString(),
                                r.purchaseAt?.toString(), r.rawJson, r.status.name,
                                r.createdAt.toString(), r.updatedAt.toString()
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_LINE_ITEMS,
                        BackupFormat.HEADER_LINE_ITEMS,
                        lineItems.map { li ->
                            listOf(
                                li.id, li.receiptId, li.name, li.quantityX1000.toString(),
                                li.priceKopecks.toString(), li.totalKopecks.toString(),
                                li.categoryId, li.sortOrder.toString()
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_BUDGETS,
                        BackupFormat.HEADER_BUDGETS,
                        budgets.map { b ->
                            listOf(
                                b.id, b.categoryId, b.year.toString(), b.month.toString(),
                                b.limitKopecks.toString(),
                                if (b.notifyOnExceed) "1" else "0",
                                b.createdAt.toString(), b.updatedAt.toString()
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_ACCOUNTS,
                        BackupFormat.HEADER_ACCOUNTS,
                        accounts.map { a ->
                            listOf(
                                a.id, a.name, a.type.name, a.initialBalanceKopecks.toString(),
                                a.color.toString(), a.icon, a.sortOrder.toString(),
                                if (a.isArchived) "1" else "0",
                                if (a.isSystem) "1" else "0",
                                a.createdAt.toString(), a.updatedAt.toString(),
                                if (a.isShared) "1" else "0"
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_TRANSFERS,
                        BackupFormat.HEADER_TRANSFERS,
                        transfers.map { tr ->
                            listOf(
                                tr.id, tr.fromAccountId, tr.toAccountId,
                                tr.amountKopecks.toString(), tr.dateEpochDay.toString(),
                                tr.note, tr.createdAt.toString(), tr.updatedAt.toString()
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_RECURRING,
                        BackupFormat.HEADER_RECURRING,
                        recurring.map { r ->
                            listOf(
                                r.id, r.title, r.type.name, r.amountKopecks.toString(),
                                r.accountId, r.categoryId, r.note, r.frequency.name,
                                r.dayOfMonth?.toString(), r.nextRunEpochDay.toString(),
                                if (r.autoCreate) "1" else "0",
                                if (r.isActive) "1" else "0",
                                r.createdAt.toString(), r.updatedAt.toString()
                            )
                        }
                    )
                    writeCsv(
                        zip,
                        BackupFormat.FILE_GOALS,
                        BackupFormat.HEADER_GOALS,
                        goals.map { g ->
                            listOf(
                                g.id, g.name, g.targetKopecks.toString(),
                                g.savedKopecks.toString(), g.targetEpochDay?.toString(),
                                g.accountId, g.icon, g.color.toString(),
                                g.createdAt.toString(), g.updatedAt.toString()
                            )
                        }
                    )
                    zip.putNextEntry(ZipEntry(BackupFormat.FILE_META))
                    zip.write(metaJson(meta).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            } ?: return@withContext Result.failure(IllegalStateException("cannot open output"))

            dataStore.setLastBackupAt(System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun writeCsv(
        zip: ZipOutputStream,
        name: String,
        header: String,
        rows: List<List<String?>>
    ) {
        zip.putNextEntry(ZipEntry(name))
        val writer = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
        writer.write(CsvUtil.BOM)
        writer.write(header)
        writer.newLine()
        rows.forEach { row -> writer.write(CsvUtil.writeLine(row)) }
        writer.flush()
        zip.closeEntry()
    }

    private fun metaJson(meta: BackupMeta): String {
        val counts = meta.counts.entries.joinToString(",") { (k, v) ->
            "\"$k\":$v"
        }
        return """{"schema_version":${meta.schemaVersion},"app_version":"${meta.appVersion}",""" +
            """"exported_at":${meta.exportedAt},"counts":{$counts}}"""
    }
}
