---
name: room-migration
description: Чек-лист изменения схемы CentsortDatabase (Room + SQLCipher) — миграции, entities, DAO, синхронизация BackupExporter/BackupImporter. Использовать при любом изменении моделей данных.
---

# Room Migration (CentsortDatabase)

БД: `app/src/main/java/com/centsort/app/data/local/CentsortDatabase.kt`
Шифрование: SQLCipher через `SupportOpenHelperFactory` (см. `di/DatabaseModule.kt`).
Схемы: `app/schemas/com.centsort.app.data.local.CentsortDatabase/` (exportSchema = true).
Текущая версия: **2**.

## Чек-лист при изменении схемы

### 1. Entity
- Изменить/добавить `@Entity` в `data/local/entity/`.
- Новые поля: значения по умолчанию или `@ColumnInfo(defaultValue = ...)` — иначе миграция сломается.
- Первичные ключи — `String` (UUID), не Int (кроме sortOrder и т.п.).

### 2. Database
- Увеличить `version = N` в `@Database`.
- Добавить `Migration(N-1, N)` в `companion object` как `val MIGRATION_X_Y`.
- Зарегистрировать в `di/DatabaseModule.kt`: `.addMigrations(...)` — перечислить ВСЕ миграции по порядку.
- `fallbackToDestructiveMigration` НЕ использовать (потеря данных пользователя).

### 3. Миграция — правила
- Писать на `SupportSQLiteDatabase.execSQL` (SQLite-синтаксис, не Room).
- `CREATE TABLE IF NOT EXISTS`, `ALTER TABLE ... ADD COLUMN`, пересоздание таблиц через `*_new` + `INSERT INTO ... SELECT` + `DROP` + `RENAME` (см. `MIGRATION_1_2` как образец).
- При добавлении колонки в `transactions` — обновить `DEFAULT_ACCOUNT_ID`-совместимые значения.
- Внешние ключи: `FOREIGN KEY ... ON DELETE RESTRICT/SET NULL` — явно.
- Индексы пересоздавать после `RENAME TO`.

### 4. DAO
- Обновить `@Query`/`@Insert`/`@Update`/`@Delete` в `data/local/dao/`.
- Suspend-функции для всех операций; `Flow` для наблюдаемых запросов.
- Новые поля — включить в `SELECT *`/projection автоматически (Room генерирует).

### 5. Синхронизация бэкапа (ОБЯЗАТЕЛЬНО)
- `data/backup/BackupFormat.kt`: обновить `HEADER_*` и `FILE_*` константы.
- `data/backup/BackupExporter.kt`: добавить новые поля в `writeCsv` rows (порядок = порядок заголовка).
- `data/backup/BackupImporter.kt`: обновить `parse*` методы — `cols.size` проверки, `cols[N]` индексы, `valueOf`/`toLong`/`toInt`.
- `data/backup/BackupModels.kt`: `BackupMeta.schemaVersion` — увеличить (сейчас 2).
- Поддержать чтение СТАРОГО формата (v1) в импортере — см. `parseTransactions` (ветки `isV2`/`isV1`).

### 6. Проверка
- `kspDebugKotlin` должен сгенерировать новую схему в `app/schemas/.../N.json`.
- `.\gradlew.bat compileDebugKotlin` — без ошибок.
- Ручной тест: установить старую версию → обновить → проверить, что данные на месте и миграция прошла.

## Запрещено
- `fallbackToDestructiveMigration()` / `fallbackToDestructiveMigrationOnDowngrade()`.
- Изменение имён существующих колонок без миграции.
- `Double`/`Float` для денег — только `Long` (копейки).
