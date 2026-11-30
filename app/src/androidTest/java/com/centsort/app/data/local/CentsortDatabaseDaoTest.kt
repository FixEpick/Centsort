package com.centsort.app.data.local

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.ReceiptSource
import com.centsort.app.data.local.model.ReceiptStatus
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CentsortDatabaseDaoTest {

    private lateinit var db: CentsortDatabase

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            CentsortDatabase::class.java
        ).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend inline fun <reified T : Throwable> assertFailsWith(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return
            throw e
        }
        throw AssertionError("Expected ${T::class.simpleName}")
    }

    // ── helpers ──────────────────────────────────────────────────────

    private fun account(id: String = CentsortDatabase.DEFAULT_ACCOUNT_ID) = AccountEntity(
        id = id, name = "Main", type = AccountType.CASH,
        initialBalanceKopecks = 0L, color = 0L, icon = "wallet",
        sortOrder = 0, isArchived = false, isSystem = true,
        createdAt = 1L, updatedAt = 1L
    )

    private fun category(id: String = "cat-1", name: String = "Food") = CategoryEntity(
        id = id, name = name, type = CategoryType.EXPENSE, icon = "i", color = 0L,
        sortOrder = 0, isArchived = false, isSystem = false,
        createdAt = 1L, updatedAt = 1L
    )

    private fun transaction(
        id: String = "tx-1",
        categoryId: String = "cat-1",
        receiptId: String? = null,
        accountId: String = CentsortDatabase.DEFAULT_ACCOUNT_ID
    ) = TransactionEntity(
        id = id, type = TransactionType.EXPENSE, amountKopecks = 100L,
        categoryId = categoryId,
        dateEpochDay = LocalDate.now().toEpochDay(),
        note = null, source = TransactionSource.MANUAL,
        receiptId = receiptId, accountId = accountId,
        createdAt = 1L, updatedAt = 1L
    )

    private fun receipt(
        id: String = "rc-1",
        fn: String = "1234567890",
        fd: String = "1",
        fp: String = "2"
    ) = ReceiptEntity(
        id = id, source = ReceiptSource.QR_FNS,
        fn = fn, fd = fd, fp = fp,
        sellerName = null, sellerInn = null, totalKopecks = 100L,
        purchaseAt = null, rawJson = null,
        status = ReceiptStatus.SAVED,
        createdAt = 1L, updatedAt = 1L
    )

    private fun lineItem(id: String, receiptId: String, categoryId: String? = null) =
        LineItemEntity(
            id = id, receiptId = receiptId, name = "Item",
            quantityX1000 = 1000L, priceKopecks = 100L, totalKopecks = 100L,
            categoryId = categoryId, sortOrder = 0
        )

    // ── FK RESTRICT ──────────────────────────────────────────────────

    @Test
    fun deleteCategoryWithTransactionsIsRestricted() = runBlocking {
        db.accountDao().insert(account())
        db.categoryDao().insert(category())
        db.transactionDao().insert(transaction())

        val cat = db.categoryDao().getById("cat-1")!!
        assertFailsWith<android.database.sqlite.SQLiteConstraintException> {
            db.categoryDao().delete(cat)
        }
    }

    @Test
    fun deleteAccountWithTransactionsIsRestricted() = runBlocking {
        db.accountDao().insert(account())
        db.categoryDao().insert(category())
        db.transactionDao().insert(transaction())

        val acc = db.accountDao().getById(CentsortDatabase.DEFAULT_ACCOUNT_ID)!!
        assertFailsWith<android.database.sqlite.SQLiteConstraintException> {
            db.accountDao().delete(acc)
        }
    }

    // ── UNIQUE(fn, fd, fp) ───────────────────────────────────────────

    @Test
    fun duplicateReceiptFnFdFpRejected() = runBlocking {
        db.receiptDao().insert(receipt(id = "rc-1"))
        assertFailsWith<android.database.sqlite.SQLiteConstraintException> {
            db.receiptDao().insert(receipt(id = "rc-2"))
        }
    }

    @Test
    fun sameFnDifferentFdFpAllowed() = runBlocking {
        db.receiptDao().insert(receipt(id = "rc-1", fd = "1", fp = "2"))
        db.receiptDao().insert(receipt(id = "rc-2", fd = "2", fp = "3"))
        assertEquals(2, db.receiptDao().getAll().size)
    }

    // ── CASCADE / SET NULL ───────────────────────────────────────────

    @Test
    fun lineItemsCascadeOnReceiptDelete() = runBlocking {
        db.receiptDao().insert(receipt())
        db.lineItemDao().insertAll(
            listOf(lineItem("li-1", "rc-1"), lineItem("li-2", "rc-1"))
        )
        assertEquals(2, db.lineItemDao().getAll().size)

        db.receiptDao().deleteById("rc-1")
        assertTrue(db.lineItemDao().getAll().isEmpty())
    }

    @Test
    fun transactionReceiptIdSetNullOnReceiptDelete() = runBlocking {
        db.accountDao().insert(account())
        db.categoryDao().insert(category())
        db.receiptDao().insert(receipt())
        db.transactionDao().insert(transaction(receiptId = "rc-1"))

        db.receiptDao().deleteById("rc-1")
        val tx = db.transactionDao().getById("tx-1")!!
        assertNull(tx.receiptId)
    }

    @Test
    fun budgetCascadesOnCategoryDelete() = runBlocking {
        db.categoryDao().insert(category())
        db.budgetDao().insert(
            BudgetEntity(
                id = "bud-1", categoryId = "cat-1", year = 2024, month = 1,
                limitKopecks = 1000L, notifyOnExceed = true,
                createdAt = 1L, updatedAt = 1L
            )
        )
        db.categoryDao().delete(db.categoryDao().getById("cat-1")!!)
        assertNull(db.budgetDao().getById("bud-1"))
    }

    // ── Пакетный импорт: дубликаты и история категорий ───────────────

    private fun importTx(
        id: String,
        categoryId: String = "cat-1",
        amountKopecks: Long = 45_200L,
        type: TransactionType = TransactionType.EXPENSE,
        day: Long = LocalDate.of(2026, 11, 30).toEpochDay(),
        note: String? = "Fix Price"
    ) = TransactionEntity(
        id = id, type = type, amountKopecks = amountKopecks,
        categoryId = categoryId, dateEpochDay = day,
        note = note, source = TransactionSource.IMPORT,
        receiptId = null, accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
        createdAt = 1L, updatedAt = 1L
    )

    @Test
    fun findByDateAmountTypeFindsDuplicateCandidate() = runBlocking {
        db.accountDao().insert(account())
        db.categoryDao().insert(category())
        db.transactionDao().insert(importTx("tx-1"))

        val found = db.transactionDao().findByDateAmountType(
            LocalDate.of(2026, 11, 30).toEpochDay(), 45_200L, TransactionType.EXPENSE
        )
        assertEquals(1, found.size)
        assertEquals("tx-1", found[0].id)

        // Другая сумма / тип / дата — не дубликат
        assertTrue(
            db.transactionDao().findByDateAmountType(
                LocalDate.of(2026, 11, 30).toEpochDay(), 45_201L, TransactionType.EXPENSE
            ).isEmpty()
        )
        assertTrue(
            db.transactionDao().findByDateAmountType(
                LocalDate.of(2026, 11, 30).toEpochDay(), 45_200L, TransactionType.INCOME
            ).isEmpty()
        )
        assertTrue(
            db.transactionDao().findByDateAmountType(
                LocalDate.of(2026, 11, 29).toEpochDay(), 45_200L, TransactionType.EXPENSE
            ).isEmpty()
        )
    }

    @Test
    fun findTopCategoryIdByNoteReturnsMostFrequent() = runBlocking {
        db.accountDao().insert(account())
        db.categoryDao().insert(category(id = "cat-1", name = "Продукты"))
        db.categoryDao().insert(category(id = "cat-2", name = "Быт"))
        db.transactionDao().insertAll(
            listOf(
                importTx("tx-1", categoryId = "cat-1", note = "Fix Price"),
                importTx("tx-2", categoryId = "cat-1", note = "Fix Price"),
                importTx("tx-3", categoryId = "cat-2", note = "Fix Price"),
                importTx("tx-4", categoryId = "cat-2", note = "Другой магазин")
            )
        )
        assertEquals(
            "cat-1",
            db.transactionDao().findTopCategoryIdByNote("Fix Price")
        )
        assertEquals(
            "cat-2",
            db.transactionDao().findTopCategoryIdByNote("Другой магазин")
        )
        assertNull(db.transactionDao().findTopCategoryIdByNote("Нет такого"))
    }

    @Test
    fun lineItemCategoryIdSetNullOnCategoryDelete() = runBlocking {
        db.categoryDao().insert(category())
        db.receiptDao().insert(receipt())
        db.lineItemDao().insertAll(listOf(lineItem("li-1", "rc-1", categoryId = "cat-1")))

        db.categoryDao().delete(db.categoryDao().getById("cat-1")!!)
        val items = db.lineItemDao().getAll()
        assertEquals(1, items.size)
        assertNull(items[0].categoryId)
    }
}
