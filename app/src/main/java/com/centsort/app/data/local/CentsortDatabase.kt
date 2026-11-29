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
import com.centsort.app.data.local.dao.TransferDao
import com.centsort.app.data.local.dao.TransactionDao
import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.data.local.entity.TransactionEntity

const val DB_SCHEMA_VERSION = 2

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        ReceiptEntity::class,
        LineItemEntity::class,
        BudgetEntity::class,
        AccountEntity::class,
        TransferEntity::class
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
    }
}
