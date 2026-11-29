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
class CentsortDatabaseMigrationTest {

    private val testDb = "migration-test-db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CentsortDatabase::class.java
    )

    @Test
    fun migrate1To2() {
        // Создаём БД версии 1 и закрываем
        helper.createDatabase(testDb, 1).close()

        // Мигрируем до версии 2 с валидацией схемы по 2.json
        val db = helper.runMigrationsAndValidate(
            testDb, 2, true, CentsortDatabase.MIGRATION_1_2
        )

        // Проверяем, что созданы новые таблицы и дефолтный счёт
        db.query("SELECT COUNT(*) FROM accounts").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        db.query(
            "SELECT COUNT(*) FROM accounts WHERE id = '${CentsortDatabase.DEFAULT_ACCOUNT_ID}'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM transfers").use { c ->
            assertTrue(c.moveToFirst())
        }
        // transactions теперь содержит account_id
        db.query("PRAGMA table_info(transactions)").use { c ->
            var hasAccountId = false
            while (c.moveToNext()) {
                if (c.getString(1) == "account_id") hasAccountId = true
            }
            assertTrue("account_id column missing", hasAccountId)
        }
        db.close()
    }
}
