package com.centsort.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.domain.model.AccountType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SavingsGoalRepositoryTest {

    private lateinit var db: CentsortDatabase
    private lateinit var repository: SavingsGoalRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java).build()
        val accountRepository = AccountRepository(db)
        val transferRepository = TransferRepository(db)
        repository = SavingsGoalRepository(db, accountRepository, transferRepository)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun account(id: String, name: String, initial: Long = 0L) = AccountEntity(
        id = id, name = name, type = AccountType.CASH,
        initialBalanceKopecks = initial, color = 0L, icon = "wallet",
        sortOrder = 0, isArchived = false, isSystem = false,
        createdAt = 1L, updatedAt = 1L
    )

    private suspend fun seedAccounts() {
        db.accountDao().insert(account("acc-1", "Main"))
        db.accountDao().insert(account("acc-2", "Card"))
    }

    private suspend fun createGoal(accountId: String?): String {
        val result = repository.create(
            name = "Goal", targetKopecks = 1_000_000L,
            targetEpochDay = null, accountId = accountId,
            icon = "savings", color = 0L
        )
        return result.getOrThrow().id
    }

    @Test
    fun `virtual goal topUp increases progress`() = runBlocking {
        val goalId = createGoal(accountId = null)
        repository.topUp(goalId, 500_000L, null).getOrThrow()
        val goal = repository.getById(goalId)!!
        assertEquals(500_000L, goal.progressKopecks)
        assertEquals(500_000L, goal.savedKopecks)
    }

    @Test
    fun `bound goal topUp without source account increases visible progress`() = runBlocking {
        seedAccounts()
        val goalId = createGoal(accountId = "acc-1")
        repository.topUp(goalId, 500_000L, null).getOrThrow()
        val goal = repository.getById(goalId)!!
        // Баланс счёта 0 + виртуальная часть 500000 — прогресс виден
        assertEquals(500_000L, goal.progressKopecks)
        assertEquals(0, db.transferDao().count())
    }

    @Test
    fun `bound goal topUp with source account creates transfer`() = runBlocking {
        seedAccounts()
        val goalId = createGoal(accountId = "acc-1")
        repository.topUp(goalId, 500_000L, "acc-2").getOrThrow()
        val goal = repository.getById(goalId)!!
        // Прогресс = баланс acc-1 (500000 через входящий перевод)
        assertEquals(500_000L, goal.progressKopecks)
        val transfers = db.transferDao().getAll()
        assertEquals(1, transfers.size)
        assertEquals("acc-2", transfers[0].fromAccountId)
        assertEquals("acc-1", transfers[0].toAccountId)
        assertEquals(500_000L, transfers[0].amountKopecks)
    }

    @Test
    fun `virtual goal withdraw reduces saved amount`() = runBlocking {
        val goalId = createGoal(accountId = null)
        repository.topUp(goalId, 500_000L, null).getOrThrow()
        repository.withdraw(goalId, 200_000L, null).getOrThrow()
        val goal = repository.getById(goalId)!!
        assertEquals(300_000L, goal.progressKopecks)
    }

    @Test
    fun `withdraw more than progress fails`() = runBlocking {
        val goalId = createGoal(accountId = null)
        repository.topUp(goalId, 100_000L, null).getOrThrow()
        val result = repository.withdraw(goalId, 200_000L, null)
        assertTrue(result.isFailure)
    }

    @Test
    fun `bound goal withdraw to account creates reverse transfer`() = runBlocking {
        seedAccounts()
        val goalId = createGoal(accountId = "acc-1")
        repository.topUp(goalId, 500_000L, "acc-2").getOrThrow()
        repository.withdraw(goalId, 200_000L, "acc-2").getOrThrow()
        val goal = repository.getById(goalId)!!
        // acc-1: +500000 -200000 = 300000
        assertEquals(300_000L, goal.progressKopecks)
        val transfers = db.transferDao().getAll()
        assertEquals(2, transfers.size)
        val reverse = transfers.first { it.note == "goal-withdraw:$goalId" }
        assertEquals("acc-1", reverse.fromAccountId)
        assertEquals("acc-2", reverse.toAccountId)
        assertEquals(200_000L, reverse.amountKopecks)
    }

    @Test
    fun `bound goal withdraw without account reduces virtual part`() = runBlocking {
        seedAccounts()
        val goalId = createGoal(accountId = "acc-1")
        repository.topUp(goalId, 500_000L, null).getOrThrow()
        repository.withdraw(goalId, 200_000L, null).getOrThrow()
        val goal = repository.getById(goalId)!!
        assertEquals(300_000L, goal.progressKopecks)
        assertEquals(0, db.transferDao().count())
    }

    @Test
    fun `topUp and withdraw do not create transactions`() = runBlocking {
        seedAccounts()
        val goalId = createGoal(accountId = "acc-1")
        repository.topUp(goalId, 500_000L, "acc-2").getOrThrow()
        repository.withdraw(goalId, 200_000L, "acc-2").getOrThrow()
        assertEquals(0, db.transactionDao().count())
    }

    @Test
    fun `observeAll emits updated progress`() = runBlocking {
        val goalId = createGoal(accountId = null)
        repository.topUp(goalId, 100_000L, null).getOrThrow()
        val goals = repository.observeAll().first()
        assertEquals(1, goals.size)
        assertEquals(100_000L, goals[0].progressKopecks)
    }
}
