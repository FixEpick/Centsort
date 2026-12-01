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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyPackageTest {

    private lateinit var context: Context
    private lateinit var db: CentsortDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `build parse roundtrip preserves data`() = runBlocking {
        val now = System.currentTimeMillis()
        db.accountDao().insert(
            AccountEntity(
                id = "acc-1", name = "Joint", type = AccountType.CASH,
                initialBalanceKopecks = 100L, color = 0L, icon = "wallet",
                sortOrder = 0, isArchived = false, isSystem = false, isShared = true,
                createdAt = now, updatedAt = now
            )
        )
        db.categoryDao().insert(
            CategoryEntity(
                id = "cat-1", name = "Food", type = CategoryType.EXPENSE, icon = "i",
                color = 0L, sortOrder = 0, isArchived = false, isSystem = false,
                createdAt = now, updatedAt = now
            )
        )
        db.transactionDao().insert(
            TransactionEntity(
                id = "tx-1", type = TransactionType.EXPENSE, amountKopecks = 500L,
                categoryId = "cat-1", dateEpochDay = LocalDate.now().toEpochDay(),
                note = "note, with comma", source = TransactionSource.MANUAL,
                receiptId = null, accountId = "acc-1",
                authorName = "Partner", isDeleted = false,
                createdAt = now, updatedAt = now
            )
        )

        val zipped = FamilyPackage.build(db, "Partner")
        val restored = FamilyPackage.parse(zipped)

        assertEquals("Partner", restored.author)
        assertEquals(1, restored.accounts.size)
        assertEquals("Joint", restored.accounts[0].name)
        assertEquals(1, restored.transactions.size)
        val tx = restored.transactions[0]
        assertEquals("tx-1", tx.id)
        assertEquals(500L, tx.amountKopecks)
        assertEquals("Partner", tx.authorName)
        assertEquals("note, with comma", tx.note)
        assertEquals(1, restored.categories.size)
    }

    @Test
    fun `encrypted package decrypts with same password`() = runBlocking {
        val zipped = FamilyPackage.build(db, "A")
        val encrypted = FamilyCrypto.encrypt("pw", zipped)
        val decrypted = FamilyCrypto.decrypt("pw", encrypted)
        val restored = FamilyPackage.parse(decrypted)
        assertEquals("A", restored.author)
        assertNotNull(restored)
    }
}
