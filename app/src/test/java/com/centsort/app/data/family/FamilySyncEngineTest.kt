package com.centsort.app.data.family

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilySyncEngineTest {

    private lateinit var context: Context
    private lateinit var db: CentsortDatabase
    private lateinit var engine: FamilySyncEngine

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java).build()
        engine = FamilySyncEngine(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun account(
        id: String, name: String, shared: Boolean = true, initial: Long = 0L
    ) = AccountEntity(
        id = id, name = name, type = AccountType.CASH,
        initialBalanceKopecks = initial, color = 0L, icon = "wallet",
        sortOrder = 0, isArchived = false, isSystem = false, isShared = shared,
        createdAt = 1L, updatedAt = 1L
    )

    private fun category(
        id: String, name: String, type: CategoryType = CategoryType.EXPENSE,
        updatedAt: Long = 1L
    ) = CategoryEntity(
        id = id, name = name, type = type, icon = "i", color = 0L,
        sortOrder = 0, isArchived = false, isSystem = false,
        createdAt = 1L, updatedAt = updatedAt
    )

    private fun transaction(
        id: String, accountId: String, categoryId: String,
        amount: Long = 1000L, updatedAt: Long = 1_000L,
        author: String? = "Partner", deleted: Boolean = false,
        type: TransactionType = TransactionType.EXPENSE
    ) = TransactionEntity(
        id = id, type = type, amountKopecks = amount, categoryId = categoryId,
        dateEpochDay = LocalDate.now().toEpochDay(), note = null,
        source = TransactionSource.MANUAL, receiptId = null, accountId = accountId,
        authorName = author, isDeleted = deleted,
        createdAt = 1L, updatedAt = updatedAt
    )

    private fun packageData(
        accounts: List<AccountEntity> = emptyList(),
        transactions: List<TransactionEntity> = emptyList(),
        categories: List<CategoryEntity> = emptyList()
    ) = FamilyPackage.Data(
        author = "Partner", exportedAt = 1L,
        accounts = accounts, transactions = transactions,
        categories = categories, recurring = emptyList(),
        goals = emptyList(), transfers = emptyList()
    )

    @Test
    fun `merge adds partner transactions and recalculates balance`() = runBlocking {
        db.accountDao().insert(account("acc-1", "Joint"))
        db.categoryDao().insert(category("cat-1", "Food"))

        val report = engine.merge(
            packageData(
                transactions = listOf(
                    transaction("tx-1", "acc-1", "cat-1", amount = 5000L)
                )
            )
        )

        assertEquals(1, report.transactionsAdded)
        val tx = db.transactionDao().getById("tx-1")
        assertNotNull(tx)
        assertEquals("Partner", tx!!.authorName)
        // Баланс счёта: 0 - 5000 = -5000
        val balance = db.transactionDao().sumExpenseByAccount("acc-1")
        assertEquals(5000L, balance)
    }

    @Test
    fun `merge matches categories by name and type case-insensitively`() = runBlocking {
        db.accountDao().insert(account("acc-1", "Joint"))
        db.categoryDao().insert(category("cat-local", "food")) // lowercase

        val report = engine.merge(
            packageData(
                categories = listOf(category("cat-remote", "FOOD")),
                transactions = listOf(
                    transaction("tx-1", "acc-1", "cat-remote")
                )
            )
        )

        // Дубликат категории не создан, транзакция привязана к локальной
        assertEquals(0, report.categoriesAdded)
        assertEquals(1, db.categoryDao().getAll().size)
        val tx = db.transactionDao().getById("tx-1")!!
        assertEquals("cat-local", tx.categoryId)
    }

    @Test
    fun `merge applies LWW - older update does not overwrite`() = runBlocking {
        db.accountDao().insert(account("acc-1", "Joint"))
        db.categoryDao().insert(category("cat-1", "Food"))
        db.transactionDao().insert(
            transaction("tx-1", "acc-1", "cat-1", amount = 100L, updatedAt = 5_000L, author = "Me")
        )

        // Входящий пакет старше локального
        engine.merge(
            packageData(
                transactions = listOf(
                    transaction("tx-1", "acc-1", "cat-1", amount = 999L, updatedAt = 1_000L)
                )
            )
        )
        assertEquals(100L, db.transactionDao().getById("tx-1")!!.amountKopecks)

        // Более новый входящий — перезаписывает
        engine.merge(
            packageData(
                transactions = listOf(
                    transaction("tx-1", "acc-1", "cat-1", amount = 777L, updatedAt = 9_000L)
                )
            )
        )
        assertEquals(777L, db.transactionDao().getById("tx-1")!!.amountKopecks)
    }

    @Test
    fun `merge propagates soft delete`() = runBlocking {
        db.accountDao().insert(account("acc-1", "Joint"))
        db.categoryDao().insert(category("cat-1", "Food"))
        db.transactionDao().insert(
            transaction("tx-1", "acc-1", "cat-1", updatedAt = 1_000L)
        )

        engine.merge(
            packageData(
                transactions = listOf(
                    transaction("tx-1", "acc-1", "cat-1", updatedAt = 2_000L, deleted = true)
                )
            )
        )

        val tx = db.transactionDao().getById("tx-1")!!
        assertTrue(tx.isDeleted)
        // Мягко удалённая операция не попадает в выборки
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun `merge skips transactions on personal accounts`() = runBlocking {
        db.accountDao().insert(account("acc-personal", "Mine", shared = false))
        db.categoryDao().insert(category("cat-1", "Food"))

        val report = engine.merge(
            packageData(
                transactions = listOf(
                    transaction("tx-1", "acc-personal", "cat-1")
                )
            )
        )

        assertEquals(1, report.transactionsSkipped)
        assertNull(db.transactionDao().getById("tx-1"))
    }

    @Test
    fun `merge adds shared account from partner`() = runBlocking {
        val report = engine.merge(
            packageData(accounts = listOf(account("acc-p", "Partner Card")))
        )
        assertEquals(1, report.accountsAdded)
        val acc = db.accountDao().getById("acc-p")!!
        assertTrue(acc.isShared)
    }
}
