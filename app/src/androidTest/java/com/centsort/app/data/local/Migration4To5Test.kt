package com.centsort.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration4To5Test {

    private val testDb = "migration-4-5-test-db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CentsortDatabase::class.java
    )

    @Test
    fun migrate4To5() {
        // Создаём БД версии 4 и вставляем тестовые данные
        helper.createDatabase(testDb, 4).use { db ->
            db.execSQL(
                """INSERT INTO accounts (id, name, type, initial_balance_kopecks, color, icon,
                    sort_order, is_archived, is_system, created_at, updated_at)
                    VALUES ('acc-1', 'Main', 'CASH', 0, 0, 'wallet', 0, 0, 0, 1, 1)"""
            )
            db.execSQL(
                """INSERT INTO categories (id, name, type, icon, color, sortOrder,
                    isArchived, isSystem, createdAt, updatedAt)
                    VALUES ('cat-1', 'Food', 'EXPENSE', 'i', 0, 0, 0, 0, 1, 1)"""
            )
            db.execSQL(
                """INSERT INTO transactions (id, type, amountKopecks, categoryId, dateEpochDay,
                    note, source, receiptId, account_id, createdAt, updatedAt)
                    VALUES ('tx-1', 'EXPENSE', 1000, 'cat-1', 20000, NULL, 'MANUAL', NULL,
                    'acc-1', 1, 1)"""
            )
        }

        val db = helper.runMigrationsAndValidate(
            testDb, 5, true, CentsortDatabase.MIGRATION_4_5
        )

        // Новые колонки существуют с дефолтами
        db.query("SELECT author_name, is_deleted FROM transactions WHERE id = 'tx-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(null, c.getString(0))
            assertEquals(0, c.getInt(1))
        }
        db.query("SELECT is_shared FROM accounts WHERE id = 'acc-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        db.close()
    }
}
