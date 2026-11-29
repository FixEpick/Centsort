---
name: backup-zip
description: Спецификация ZIP-архива бэкапа Centsort (meta.json + 7 CSV в UTF-8 с BOM и разделителем ';'), импорт в одной транзакции Room (режимы MERGE/REPLACE, матчинг категорий по id или name+type, выгрузка битых строк в import_errors.csv) и SAF + WorkManager.
---

# Backup ZIP (Centsort)

Файлы: `data/backup/` (BackupFormat, BackupModels, BackupExporter, BackupImporter, CsvUtil, ImportException), `work/BackupWorker.kt`, `work/BackupScheduler.kt`, `ui/settings/` (экспорт/импорт через SAF).

## Формат архива

ZIP-файл, внутри — `meta.json` + CSV-файлы. Все CSV: **UTF-8 с BOM** (`CsvUtil.BOM`), разделитель **`;`**, экранирование кавычек по RFC 4180 (`""` для `"`).

### meta.json
```json
{"schema_version":2,"app_version":"1.0","exported_at":1730000000000,"counts":{"categories":6,"transactions":10,...}}
```
`schema_version` сейчас = **2**. Импортер принимает `1..2`.

### CSV-файлы и заголовки (BackupFormat.HEADER_*)

| Файл | Заголовок |
|---|---|
| `categories.csv` | `id;name;type;icon;color;sort_order;is_archived;is_system;created_at;updated_at` |
| `transactions.csv` | `id;type;amount_kopecks;category_id;date_epoch_day;note;source;receipt_id;account_id;created_at;updated_at` |
| `receipts.csv` | `id;source;fn;fd;fp;seller_name;seller_inn;total_kopecks;purchase_at;raw_json;status;created_at;updated_at` |
| `line_items.csv` | `id;receipt_id;name;quantity_x1000;price_kopecks;total_kopecks;category_id;sort_order` |
| `budgets.csv` | `id;category_id;year;month;limit_kopecks;notify_on_exceed;created_at;updated_at` |
| `accounts.csv` | `id;name;type;initial_balance_kopecks;color;icon;sort_order;is_archived;is_system;created_at;updated_at` |
| `transfers.csv` | `id;from_account_id;to_account_id;amount_kopecks;date_epoch_day;note;created_at;updated_at` |

Пустые значения — пустая строка (не `null`). Булевы — `1`/`0`. Деньги — `Long` копейки, даты — `epochDay`/`epochMilli`.

## Экспорт (BackupExporter)

- `exportTo(uri: Uri)` — читает все таблицы через DAO, пишет ZIP через `contentResolver.openOutputStream(uri).use { ZipOutputStream(...) }`.
- Порядок записей в CSV = порядок заголовка. `meta.json` пишется последним.
- После успеха — `dataStore.setLastBackupAt(now)`.

## Импорт (BackupImporter)

### Чтение
- `readArchive(uri)` — `openInputStream(uri).use { ZipInputStream(...) }`, все entries в `Map<String, String>`.
- Обязательные файлы: `meta.json`, `categories.csv`, `transactions.csv`. Опциональные: `receipts`, `line_items`, `budgets`, `accounts`, `transfers`.
- `parseMeta` — ручной парсинг JSON (regex), `schemaVersion !in 1..2` → `UnsupportedSchema`.
- `csvRows` — проверка заголовка (`BadHeader`), построчный парсинг с накоплением `ImportError(file, line, reason)` — битые строки пропускаются, не роняют импорт.

### Применение — `db.withTransaction { ... }` (одна транзакция Room)

**REPLACE:** `deleteAll()` всех таблиц → `ensureDefaultAccountExists()` → `insertAll` в порядке: accounts → categories → receipts → transactions → line_items → budgets → transfers.

**MERGE:**
- Дедупликация по `id` (существующие пропускаются → `skipped`).
- **Категории** — матчинг по `id`, затем по `name + type`; при совпадении `categoryIdMap[oldId] = existingId` (ремаппинг ссылок в transactions/line_items/budgets).
- **Транзакции** — `categoryId` ремаппится, `accountId` валидируется (несуществующий → `DEFAULT_ACCOUNT_ID`), неизвестная категория → `ImportError`.
- **Переводы** — вставляются только если оба счёта существуют.
- `createdCategories` — счётчик новых категорий.

### Ошибки
- `writeErrorsFile(errors)` → `getExternalFilesDir()/import_errors_<ts>.csv` (best effort, не падает).
- `ImportResult(inserted, skipped, errors, createdCategories)`.

## SAF + WorkManager

- **Экспорт/импорт вручную** — `ActivityResultContracts.CreateDocument("application/zip")` / `OpenDocument()` в `SettingsScreen`; `takePersistableUriPermission` для папки бэкапа.
- **Автобэкап** — `BackupScheduler` (WorkManager, `@Singleton`, `WorkManager.getInstance` — `by lazy`): `PeriodicWorkRequest` для WEEKLY/MONTHLY, `OneTimeWorkRequest` для «бэкап сейчас». `BackupWorker` (`@HiltWorker`) → `BackupExporter.exportTo(uri)` в выбранную SAF-папку (`DocumentFile.fromTreeUri`).
- Напоминание о бэкапе — `BackupNotifications.showReminder()` если `lastBackupAt` старше 30 дней.

## Правила

- Все стримы — `.use { }`. Никаких `Double`/`Float`.
- Новые поля сущностей → обновить `BackupFormat.HEADER_*`, `BackupExporter`, `BackupImporter.parse*` (см. skill `room-migration`).
- `schema_version` в `meta.json` увеличивать при несовместимых изменениях формата.
