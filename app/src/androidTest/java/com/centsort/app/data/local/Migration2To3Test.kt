package com.centsort.app.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Инструментальный тест миграции Room 2 -> 3 (recurring_payments).
 * Запуск: connectedDebugAndroidTest на эмуляторе/устройстве.
 */
@RunWith(AndroidJUnit4::class)
class Migration2To3Test {

    private val testDb = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CentsortDatabase::class.java
    )

    @Test
    @Throws(IOException::class)
    fun migrate2To3_createsRecurringPaymentsTable() {
        // Создаём БД версии 2 по схеме из assets
        helper.createDatabase(testDb, 2).apply {
            // Вставляем минимальные данные в v2-таблицы для проверки сохранности
            execSQL(
                "INSERT INTO accounts (id, name, type, initial_balance_kopecks, color, icon, sort_order, is_archived, is_system, created_at, updated_at) " +
                    "VALUES ('acc-1', 'Test', 'CASH', 0, 0, 'wallet', 0, 0, 0, 1, 1)"
            )
            execSQL(
                "INSERT INTO categories (id, name, type, icon, color, sortOrder, isArchived, isSystem, createdAt, updatedAt) " +
                    "VALUES ('cat-1', 'Food', 'EXPENSE', 'cart', 0, 0, 0, 0, 1, 1)"
            )
            close()
        }

        // Мигрируем до v3
        val db = helper.runMigrationsAndValidate(testDb, 3, true, CentsortDatabase.MIGRATION_2_3)

        // Данные v2 сохранились
        db.query("SELECT COUNT(*) FROM accounts").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM categories").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        // Таблица recurring_payments существует и принимает строки
        db.execSQL(
            "INSERT INTO recurring_payments (id, title, type, amount_kopecks, account_id, category_id, note, frequency, day_of_month, next_run_epoch_day, auto_create, is_active, created_at, updated_at) " +
                "VALUES ('rp-1', 'Rent', 'EXPENSE', 500000, 'acc-1', 'cat-1', NULL, 'MONTHLY', 31, 20000, 1, 1, 1, 1)"
        )
        db.query("SELECT title, frequency, day_of_month FROM recurring_payments WHERE id = 'rp-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Rent", c.getString(0))
            assertEquals("MONTHLY", c.getString(1))
            assertEquals(31, c.getInt(2))
        }

        db.close()
    }
}
