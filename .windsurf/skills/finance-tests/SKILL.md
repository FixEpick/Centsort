---
name: finance-tests
description: Правила написания юнит-тестов для ViewModel (математика копеек, исключение переводов из статистики) и in-memory Room тестов для DAO и внешних ключей (RESTRICT / CASCADE / SET NULL).
---

# Finance Tests (Centsort)

## Общие правила

- JUnit4 (`testImplementation(libs.junit)`), Kotlin, coroutines-test для suspend/Flow.
- Тесты ViewModel — без Android-зависимостей: фейковые репозитории/DAO, `MainDispatcherRule` (или `Dispatchers.setMain`).
- Тесты DAO — in-memory Room через `Room.inMemoryDatabaseBuilder` (БЕЗ SQLCipher в тестах — обычный `SupportFactory` не нужен).
- Имена тестов — backtick-строки на русском или `method_condition_expected`.

## 1. ViewModel-тесты (математика)

Покрывать:

- **Копейки:** сложение/вычитание `Long` сумм, округление `quantity_x1000`, парсинг ввода (`MoneyParser`) — граничные значения (0, 1 копейка, `Long.MAX_VALUE`-окрестности).
- **Статистика:** `Transfer` НЕ входит в доходы/расходы/бюджеты — тест с переводом между счетами + обычными транзакциями, проверка что суммы совпадают только с транзакциями.
- **Бюджеты:** прогресс `spent/limit`, `notifyOnExceed`, граница 100%.
- **Состояние:** `uiState` обновляется корректно, ошибки → `error`/`resultMessage`, `isProcessing` сбрасывается.

Пример структуры:
```kotlin
@RunWith(JUnit4::class)
class HomeViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    private lateinit var repo: FakeTransactionRepository
    private lateinit var vm: HomeViewModel

    @Before fun setup() { repo = FakeTransactionRepository(); vm = HomeViewModel(repo, ...) }

    @Test fun `transfer is excluded from expense total`() = runTest { ... }
}
```

## 2. Room DAO-тесты (in-memory)

```kotlin
val db = Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java)
    .allowMainThreadQueries() // или runTest + Dispatchers
    .build()
```

- `context` — `ApplicationProvider.getApplicationContext()` (androidx.test) или Robolectric.
- **Миграции:** `MigrationTestHelper` — проверить `MIGRATION_1_2` на реальных данных (создать v1 → мигрировать → проверить схему/данные).
- **Внешние ключи:**
  - `ON DELETE RESTRICT` — удаление родителя при наличии детей → `SQLiteConstraintException`.
  - `ON DELETE SET NULL` — `receiptId` в transactions → `null` после удаления чека.
  - `ON DELETE CASCADE` — если есть.
  - Включить `PRAGMA foreign_keys = ON` (Room включает по умолчанию через `ForeignKey` в entity).
- **Уникальные индексы:** `receipts(fn, fd, fp)` unique — дубликат → `SQLiteConstraintException`.
- **Транзакции:** `withTransaction` — атомарность (ошибка в середине → откат).

## 3. Что НЕ тестировать юнит-тестами

- CameraX/ZXing (инструментальные тесты).
- SQLCipher-шифрование (отдельный instrumentation-тест).
- WorkManager (использовать `WorkManagerTestInitHelper`).
- UI/Compose (screenshot-тесты отдельно).

## 4. Запуск

```powershell
.\gradlew.bat testDebugUnitTest        # юнит-тесты
.\gradlew.bat connectedDebugAndroidTest  # инструментальные
```

## Правила

- Никаких `Double`/`Float` в тестовых данных — `Long` копейки.
- Тестовые даты — фиксированные `epochDay`/`epochMilli`, не `LocalDate.now()` (детерминизм).
- UUID в тестах — фиксированные строки (`"test-id-1"`), не `randomUUID()`.
