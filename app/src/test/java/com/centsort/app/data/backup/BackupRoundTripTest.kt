package com.centsort.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.SavingsGoalEntity
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRoundTripTest {

    private lateinit var context: Context
    private lateinit var db: CentsortDatabase
    private lateinit var dataStore: SettingsDataStore
    private lateinit var exporter: BackupExporter
    private lateinit var importer: BackupImporter

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = newDb()
        dataStore = SettingsDataStore(context)
        exporter = BackupExporter(db, dataStore, context)
        importer = BackupImporter(db, dataStore, context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun newDb(): CentsortDatabase =
        Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java).build()

    // ── helpers ──────────────────────────────────────────────────────

    private suspend fun seedDefaultAccount(database: CentsortDatabase) {
        val now = System.currentTimeMillis()
        database.accountDao().insert(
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

    private suspend fun seedSourceData(database: CentsortDatabase) {
        seedDefaultAccount(database)
        val now = System.currentTimeMillis()
        database.categoryDao().insert(
            CategoryEntity(
                id = "cat-1", name = "Food", type = CategoryType.EXPENSE,
                icon = "cart", color = 123L, sortOrder = 0,
                isArchived = false, isSystem = false,
                createdAt = now, updatedAt = now
            )
        )
        database.transactionDao().insert(
            TransactionEntity(
                id = "tx-1", type = TransactionType.EXPENSE,
                amountKopecks = 5_000L, categoryId = "cat-1",
                dateEpochDay = LocalDate.now().toEpochDay(),
                note = null, source = TransactionSource.MANUAL,
                receiptId = null,
                accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                createdAt = now, updatedAt = now
            )
        )
        database.savingsGoalDao().insert(
            SavingsGoalEntity(
                id = "goal-1", name = "Vacation", targetKopecks = 100_000L,
                savedKopecks = 25_000L, targetEpochDay = null,
                accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                icon = "savings", color = 0L,
                createdAt = now, updatedAt = now
            )
        )
    }

    private fun zipBytes(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun csv(header: String, vararg rows: List<String?>): String {
        val sb = StringBuilder(CsvUtil.BOM).append(header).append('\n')
        rows.forEach { sb.append(CsvUtil.writeLine(it)) }
        return sb.toString()
    }

    private fun metaJson(): String =
        """{"schema_version":2,"app_version":"1.0","exported_at":1,"counts":{}}"""

    private fun readZip(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return result
    }

    // ── tests ────────────────────────────────────────────────────────

    @Test
    fun `export produces zip with meta and csv entries`() = runBlocking {
        seedSourceData(db)
        val uri = Uri.parse("content://test/backup-export.zip")
        val baos = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, baos)

        val result = exporter.exportTo(uri)
        assertTrue(result.isSuccess)

        val entries = readZip(baos.toByteArray())
        assertNotNull(entries[BackupFormat.FILE_META])
        assertNotNull(entries[BackupFormat.FILE_CATEGORIES])
        assertNotNull(entries[BackupFormat.FILE_TRANSACTIONS])
        assertNotNull(entries[BackupFormat.FILE_ACCOUNTS])

        val categoriesCsv = entries.getValue(BackupFormat.FILE_CATEGORIES)
        assertTrue(categoriesCsv.startsWith(CsvUtil.BOM))
        assertTrue(categoriesCsv.contains(BackupFormat.HEADER_CATEGORIES))
        assertTrue(categoriesCsv.contains(';'))

        val meta = entries.getValue(BackupFormat.FILE_META)
        assertTrue(meta.contains("\"schema_version\":5"))
    }

    @Test
    fun `import REPLACE restores exported data`() = runBlocking {
        seedSourceData(db)
        val uri = Uri.parse("content://test/backup-roundtrip.zip")
        val baos = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, baos)
        assertTrue(exporter.exportTo(uri).isSuccess)

        val db2 = newDb()
        try {
            val importer2 = BackupImporter(db2, dataStore, context)
            shadowOf(context.contentResolver).registerInputStream(
                uri, ByteArrayInputStream(baos.toByteArray())
            )
            val result = importer2.apply(uri, ImportMode.REPLACE)
            assertTrue(result.isSuccess)
            assertEquals(1, db2.categoryDao().getAll().size)
            assertEquals(1, db2.transactionDao().getAll().size)
            assertEquals("cat-1", db2.transactionDao().getAll()[0].categoryId)
            assertEquals(1, db2.savingsGoalDao().getAll().size)
            assertEquals(25_000L, db2.savingsGoalDao().getAll()[0].savedKopecks)
        } finally {
            db2.close()
        }
    }

    @Test
    fun `import MERGE remaps category by name and type`() = runBlocking {
        val now = System.currentTimeMillis()
        // db2 уже содержит категорию с тем же name+type, но другим id
        db.categoryDao().insert(
            CategoryEntity(
                id = "cat-exist", name = "Food", type = CategoryType.EXPENSE,
                icon = "cart", color = 1L, sortOrder = 0,
                isArchived = false, isSystem = false,
                createdAt = now, updatedAt = now
            )
        )

        val archive = mapOf(
            BackupFormat.FILE_META to metaJson(),
            BackupFormat.FILE_CATEGORIES to csv(
                BackupFormat.HEADER_CATEGORIES,
                listOf("cat-arch", "Food", "EXPENSE", "cart", "123", "0", "0", "0", "1", "1")
            ),
            BackupFormat.FILE_TRANSACTIONS to csv(
                BackupFormat.HEADER_TRANSACTIONS,
                listOf(
                    "tx1", "EXPENSE", "5000", "cat-arch", "20000", "",
                    "MANUAL", "", CentsortDatabase.DEFAULT_ACCOUNT_ID, "1", "1"
                )
            )
        )
        val uri = Uri.parse("content://test/backup-merge.zip")
        shadowOf(context.contentResolver).registerInputStream(
            uri, ByteArrayInputStream(zipBytes(archive))
        )

        val result = importer.apply(uri, ImportMode.MERGE)
        assertTrue(result.isSuccess)

        // категория не дублируется, транзакция привязана к существующей
        assertEquals(1, db.categoryDao().getAll().size)
        val txs = db.transactionDao().getAll()
        assertEquals(1, txs.size)
        assertEquals("cat-exist", txs[0].categoryId)
    }

    @Test
    fun `broken csv rows are collected as errors`() = runBlocking {
        val archive = mapOf(
            BackupFormat.FILE_META to metaJson(),
            BackupFormat.FILE_CATEGORIES to csv(
                BackupFormat.HEADER_CATEGORIES,
                listOf("cat-1", "Food", "EXPENSE", "cart", "123", "0", "0", "0", "1", "1")
            ),
            BackupFormat.FILE_TRANSACTIONS to csv(
                BackupFormat.HEADER_TRANSACTIONS,
                listOf(
                    "tx-bad", "EXPENSE", "not-a-number", "cat-1", "20000", "",
                    "MANUAL", "", CentsortDatabase.DEFAULT_ACCOUNT_ID, "1", "1"
                ),
                listOf(
                    "tx-ok", "EXPENSE", "100", "cat-1", "20000", "",
                    "MANUAL", "", CentsortDatabase.DEFAULT_ACCOUNT_ID, "1", "1"
                )
            )
        )
        val uri = Uri.parse("content://test/backup-broken.zip")
        shadowOf(context.contentResolver).registerInputStream(
            uri, ByteArrayInputStream(zipBytes(archive))
        )

        val preview = importer.parse(uri)
        assertTrue(preview.isSuccess)
        assertTrue(preview.getOrThrow().errors.isNotEmpty())

        // parse() исчерпал зарегистрированный поток — регистрируем свежий
        shadowOf(context.contentResolver).registerInputStream(
            uri, ByteArrayInputStream(zipBytes(archive))
        )
        val result = importer.apply(uri, ImportMode.MERGE)
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().errors.isNotEmpty())
        // валидная строка всё равно импортирована
        assertEquals(1, db.transactionDao().getAll().size)
    }

    @Test
    fun `recurring payments survive export-import round trip`() = runBlocking {
        seedSourceData(db)
        val now = System.currentTimeMillis()
        db.recurringPaymentDao().insert(
            RecurringPaymentEntity(
                id = "rp-1", title = "Rent", type = TransactionType.EXPENSE,
                amountKopecks = 500_000L,
                accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                categoryId = "cat-1", note = null,
                frequency = RecurringFrequency.MONTHLY, dayOfMonth = 31,
                nextRunEpochDay = LocalDate.now().toEpochDay(),
                autoCreate = true, isActive = true,
                createdAt = now, updatedAt = now
            )
        )

        val uri = Uri.parse("content://test/backup-recurring.zip")
        val baos = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, baos)
        assertTrue(exporter.exportTo(uri).isSuccess)

        val entries = readZip(baos.toByteArray())
        assertNotNull(entries[BackupFormat.FILE_RECURRING])
        assertTrue(entries.getValue(BackupFormat.FILE_META).contains("\"schema_version\":5"))

        val db2 = newDb()
        try {
            val importer2 = BackupImporter(db2, dataStore, context)
            shadowOf(context.contentResolver).registerInputStream(
                uri, ByteArrayInputStream(baos.toByteArray())
            )
            val result = importer2.apply(uri, ImportMode.REPLACE)
            assertTrue(result.isSuccess)
            val recurring = db2.recurringPaymentDao().getAll()
            assertEquals(1, recurring.size)
            assertEquals("Rent", recurring[0].title)
            assertEquals(31, recurring[0].dayOfMonth)
            assertEquals(RecurringFrequency.MONTHLY, recurring[0].frequency)
        } finally {
            db2.close()
        }
    }

    @Test
    fun `import REPLACE removes goals absent from backup`() = runBlocking {
        // В БД уже есть цель, которой нет в архиве (нет файла goals.csv)
        seedSourceData(db)

        val archive = mapOf(
            BackupFormat.FILE_META to metaJson(),
            BackupFormat.FILE_CATEGORIES to csv(
                BackupFormat.HEADER_CATEGORIES,
                listOf("cat-1", "Food", "EXPENSE", "cart", "123", "0", "0", "0", "1", "1")
            ),
            BackupFormat.FILE_TRANSACTIONS to csv(
                BackupFormat.HEADER_TRANSACTIONS,
                listOf(
                    "tx1", "EXPENSE", "5000", "cat-1", "20000", "",
                    "MANUAL", "", CentsortDatabase.DEFAULT_ACCOUNT_ID, "1", "1"
                )
            )
        )
        val uri = Uri.parse("content://test/backup-replace-goals.zip")
        shadowOf(context.contentResolver).registerInputStream(
            uri, ByteArrayInputStream(zipBytes(archive))
        )

        val result = importer.apply(uri, ImportMode.REPLACE)
        assertTrue(result.isSuccess)
        assertEquals(0, db.savingsGoalDao().getAll().size)
        // остальные данные заменены архивом
        assertEquals(1, db.categoryDao().getAll().size)
        assertEquals(1, db.transactionDao().getAll().size)
    }

    @Test
    fun `v2 backup without recurring file imports cleanly`() = runBlocking {
        // Бэкап старого формата: meta schema_version=2, нет recurring_payments.csv
        val archive = mapOf(
            BackupFormat.FILE_META to metaJson(),
            BackupFormat.FILE_CATEGORIES to csv(
                BackupFormat.HEADER_CATEGORIES,
                listOf("cat-1", "Food", "EXPENSE", "cart", "123", "0", "0", "0", "1", "1")
            ),
            BackupFormat.FILE_TRANSACTIONS to csv(
                BackupFormat.HEADER_TRANSACTIONS,
                listOf(
                    "tx1", "EXPENSE", "5000", "cat-1", "20000", "",
                    "MANUAL", "", CentsortDatabase.DEFAULT_ACCOUNT_ID, "1", "1"
                )
            )
        )
        val uri = Uri.parse("content://test/backup-v2.zip")
        shadowOf(context.contentResolver).registerInputStream(
            uri, ByteArrayInputStream(zipBytes(archive))
        )

        val result = importer.apply(uri, ImportMode.MERGE)
        assertTrue(result.isSuccess)
        assertEquals(0, db.recurringPaymentDao().getAll().size)
        assertEquals(1, db.transactionDao().getAll().size)
    }
}
