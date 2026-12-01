package com.centsort.app.data.local

import androidx.room.Database
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.centsort.app.data.local.dao.AccountDao
import com.centsort.app.data.local.dao.BudgetDao
import com.centsort.app.data.local.dao.CategoryDao
import com.centsort.app.data.local.dao.LineItemDao
import com.centsort.app.data.local.dao.ReceiptDao
import com.centsort.app.data.local.dao.RecurringPaymentDao
import com.centsort.app.data.local.dao.SavingsGoalDao
import com.centsort.app.data.local.dao.TransferDao
import com.centsort.app.data.local.dao.TransactionDao
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.entity.SavingsGoalEntity
import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.data.local.entity.TransactionEntity

const val DB_SCHEMA_VERSION = 5

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        ReceiptEntity::class,
        LineItemEntity::class,
        BudgetEntity::class,
        AccountEntity::class,
        TransferEntity::class,
        RecurringPaymentEntity::class,
        SavingsGoalEntity::class
    ],
    version = DB_SCHEMA_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class CentsortDatabase : androidx.room.RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun receiptDao(): ReceiptDao
    abstract fun lineItemDao(): LineItemDao
    abstract fun budgetDao(): BudgetDao
    abstract fun accountDao(): AccountDao
    abstract fun transferDao(): TransferDao
    abstract fun recurringPaymentDao(): RecurringPaymentDao
    abstract fun savingsGoalDao(): SavingsGoalDao

    companion object {
        const val DEFAULT_ACCOUNT_ID = "00000000-0000-0000-0000-000000000001"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create accounts table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `accounts` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `initial_balance_kopecks` INTEGER NOT NULL,
                        `color` INTEGER NOT NULL,
                        `icon` TEXT NOT NULL,
                        `sort_order` INTEGER NOT NULL,
                        `is_archived` INTEGER NOT NULL,
                        `is_system` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounts_is_archived_sort_order` ON `accounts` (`is_archived`, `sort_order`)")

                // 2. Insert default system account "Основной"
                val now = System.currentTimeMillis()
                db.execSQL(
                    "INSERT INTO accounts (id, name, type, initial_balance_kopecks, color, icon, sort_order, is_archived, is_system, created_at, updated_at) " +
                        "VALUES ('$DEFAULT_ACCOUNT_ID', 'Основной', 'CASH', 0, -16777216, 'wallet', 0, 0, 1, $now, $now)"
                )

                // 3. Create transfers table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfers` (
                        `id` TEXT NOT NULL,
                        `from_account_id` TEXT NOT NULL,
                        `to_account_id` TEXT NOT NULL,
                        `amount_kopecks` INTEGER NOT NULL,
                        `date_epoch_day` INTEGER NOT NULL,
                        `note` TEXT,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`from_account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`to_account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_date_epoch_day` ON `transfers` (`date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_from_account_id` ON `transfers` (`from_account_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_to_account_id` ON `transfers` (`to_account_id`)")

                // 4. Recreate transactions table with account_id
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions_new` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amountKopecks` INTEGER NOT NULL,
                        `categoryId` TEXT NOT NULL,
                        `dateEpochDay` INTEGER NOT NULL,
                        `note` TEXT,
                        `source` TEXT NOT NULL,
                        `receiptId` TEXT,
                        `account_id` TEXT NOT NULL DEFAULT '$DEFAULT_ACCOUNT_ID',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`receiptId`) REFERENCES `receipts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO transactions_new (id, type, amountKopecks, categoryId, dateEpochDay, note, source, receiptId, account_id, createdAt, updatedAt)
                    SELECT id, type, amountKopecks, categoryId, dateEpochDay, note, source, receiptId, '$DEFAULT_ACCOUNT_ID', createdAt, updatedAt
                    FROM transactions
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE transactions")
                db.execSQL("ALTER TABLE transactions_new RENAME TO transactions")

                // Recreate indices for transactions
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_dateEpochDay` ON `transactions` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type_dateEpochDay` ON `transactions` (`type`, `dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_account_id` ON `transactions` (`account_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_account_id_dateEpochDay` ON `transactions` (`account_id`, `dateEpochDay`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_payments` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount_kopecks` INTEGER NOT NULL,
                        `account_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `note` TEXT,
                        `frequency` TEXT NOT NULL,
                        `day_of_month` INTEGER,
                        `next_run_epoch_day` INTEGER NOT NULL,
                        `auto_create` INTEGER NOT NULL,
                        `is_active` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_payments_is_active_next_run_epoch_day` ON `recurring_payments` (`is_active`, `next_run_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_payments_account_id` ON `recurring_payments` (`account_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_payments_category_id` ON `recurring_payments` (`category_id`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetKopecks` INTEGER NOT NULL,
                        `savedKopecks` INTEGER NOT NULL,
                        `targetEpochDay` INTEGER,
                        `account_id` TEXT,
                        `icon` TEXT NOT NULL,
                        `color` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_account_id` ON `savings_goals` (`account_id`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `author_name` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `is_deleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `is_shared` INTEGER NOT NULL DEFAULT 1")
            }
        }
    }
}
