package com.centsort.app.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.BudgetAlertService
import com.centsort.app.data.repository.BudgetRepository
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.InsightsAlertService
import com.centsort.app.data.family.FamilyP2pManager
import com.centsort.app.data.family.FamilySyncEngine
import com.centsort.app.data.repository.FamilySyncRepository
import com.centsort.app.data.repository.InsightsRepository
import com.centsort.app.data.repository.ReceiptRepository
import com.centsort.app.data.repository.RecurringPaymentRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.data.repository.TransferRepository
import com.centsort.app.domain.model.AccountType
import com.centsort.app.notifications.BudgetNotifications
import com.centsort.app.ui.home.HomeViewModel
import com.centsort.app.ui.statistics.StatisticsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeAndStatsMathTest {

    private lateinit var context: Context
    private lateinit var db: CentsortDatabase
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var transferRepository: TransferRepository
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var receiptRepository: ReceiptRepository
    private lateinit var recurringPaymentRepository: RecurringPaymentRepository

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java).build()
        val dataStore = SettingsDataStore(context)
        val budgetNotifications = BudgetNotifications(context)
        val budgetAlertService = BudgetAlertService(db, dataStore, budgetNotifications, context)
        val insightsAlertService = InsightsAlertService(db, dataStore, budgetNotifications, context)
        val familySyncRepository = FamilySyncRepository(
            context, db, dataStore, FamilySyncEngine(db), FamilyP2pManager(context)
        )
        transactionRepository = TransactionRepository(
            db, budgetAlertService, insightsAlertService, dataStore, familySyncRepository
        )
        transferRepository = TransferRepository(db)
        budgetRepository = BudgetRepository(db)
        accountRepository = AccountRepository(db)
        categoryRepository = CategoryRepository(db)
        receiptRepository = ReceiptRepository(db, budgetAlertService)
        recurringPaymentRepository = RecurringPaymentRepository(db, budgetAlertService)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun account(id: String, name: String, initial: Long = 0L) = AccountEntity(
        id = id, name = name, type = AccountType.CASH,
        initialBalanceKopecks = initial, color = 0L, icon = "wallet",
        sortOrder = 0, isArchived = false, isSystem = id == CentsortDatabase.DEFAULT_ACCOUNT_ID,
        createdAt = 1L, updatedAt = 1L
    )

    private fun category(id: String, name: String, type: CategoryType) = CategoryEntity(
        id = id, name = name, type = type, icon = "i", color = 0L,
        sortOrder = 0, isArchived = false, isSystem = false,
        createdAt = 1L, updatedAt = 1L
    )

    private fun transaction(
        id: String, type: TransactionType, amount: Long,
        categoryId: String, accountId: String = CentsortDatabase.DEFAULT_ACCOUNT_ID
    ) = TransactionEntity(
        id = id, type = type, amountKopecks = amount, categoryId = categoryId,
        dateEpochDay = LocalDate.now().toEpochDay(), note = null,
        source = TransactionSource.MANUAL, receiptId = null, accountId = accountId,
        createdAt = 1L, updatedAt = 1L
    )

    private fun seedFinanceData() = runBlocking {
        db.accountDao().insert(account(CentsortDatabase.DEFAULT_ACCOUNT_ID, "Main"))
        db.accountDao().insert(account("acc-2", "Card"))
        db.categoryDao().insert(category("cat-exp", "Food", CategoryType.EXPENSE))
        db.categoryDao().insert(category("cat-inc", "Salary", CategoryType.INCOME))
        val now = YearMonth.now()
        db.budgetDao().insert(
            BudgetEntity(
                id = "bud-1", categoryId = "cat-exp",
                year = now.year, month = now.monthValue,
                limitKopecks = 10_000L, notifyOnExceed = true,
                createdAt = 1L, updatedAt = 1L
            )
        )
        db.transactionDao().insert(transaction("tx-exp", TransactionType.EXPENSE, 5_000L, "cat-exp"))
        db.transactionDao().insert(transaction("tx-inc", TransactionType.INCOME, 20_000L, "cat-inc"))
        db.transferDao().insert(
            TransferEntity(
                id = "tr-1",
                fromAccountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                toAccountId = "acc-2",
                amountKopecks = 3_000L,
                dateEpochDay = LocalDate.now().toEpochDay(),
                note = null, createdAt = 1L, updatedAt = 1L
            )
        )
    }

    @Test
    fun `home balance includes transfers but day sums exclude them`() = runBlocking {
        seedFinanceData()
        val vm = HomeViewModel(
            transactionRepository, transferRepository, budgetRepository,
            accountRepository, receiptRepository, recurringPaymentRepository,
            InsightsRepository(db, SettingsDataStore(context)),
            com.centsort.app.data.repository.SavingsGoalRepository(
                db, accountRepository, transferRepository
            ),
            com.centsort.app.ui.home.PendingDeleteBus(),
            SettingsDataStore(context)
        )
        val state = withTimeout(5_000) {
            vm.uiState.first { it.days.isNotEmpty() }
        }

        // Баланс: acc1 = 20000 - 5000 - 3000 = 12000; acc2 = 3000; итого 15000
        assertEquals(15_000L, state.balanceKopecks)

        val day = state.days.single()
        // Перевод НЕ считается ни доходом, ни расходом
        assertEquals(5_000L, day.expenseKopecks)
        assertEquals(20_000L, day.incomeKopecks)

        // Бюджет: потрачено только по транзакциям, не по переводам
        val budget = state.budgets.single()
        assertEquals(5_000L, budget.spentKopecks)
    }

    @Test
    fun `statistics excludes transfers from income and expense`() = runBlocking {
        seedFinanceData()
        val vm = StatisticsViewModel(transactionRepository, categoryRepository, SettingsDataStore(context))
        val state = withTimeout(5_000) {
            vm.uiState.first { it.pieSlices.isNotEmpty() }
        }

        // Pie: только расходы по категориям
        assertEquals(1, state.pieSlices.size)
        assertEquals(5_000L, state.pieSlices[0].amountKopecks)

        // Monthly bar groups: доход 20000, расход 5000 — перевод 3000 не учтён
        val currentMonth = YearMonth.now().monthValue
        val totals = state.barGroups.first { it.month == currentMonth }
        assertEquals(20_000L, totals.incomeKopecks)
        assertEquals(5_000L, totals.expenseKopecks)
    }
}
