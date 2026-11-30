---
trigger: always_on
description: 
globs: 
---

- Отвечай на русском языке.
- Стек: Kotlin, Jetpack Compose (Material 3), MVVM + StateFlow, Hilt, Room + SQLCipher, Navigation Compose.
- Деньги и количества: суммы строго `Long` в копейках (`amount_kopecks`, `limit_kopecks`, `total_kopecks`, `price_kopecks`, `initial_balance_kopecks`), количество строго `Long` (`quantity_x1000`). Никаких `Double` и `Float` для расчётов — парсинг сумм только через `BigDecimal.movePointRight(2).longValueExact()`.
- Даты и ключи: даты в `epochDay` (`Long`, колонки `date_epoch_day`, `purchase_at`), первичные ключи — `UUID` (`String`), во всех сущностях обязательны поля аудита `created_at` и `updated_at` (`Long`, epoch millis).
- Переводы между счетами (`Transfer`) никогда не учитываются в доходах, расходах и бюджетах — исключать их из всех агрегирующих запросов статистики и балансов.
- UI и локализация: все тексты строго через `stringResource` (`values/strings.xml` и `values-ru/strings.xml`), форматирование чисел/валют и дат через `Locale` (`util/MoneyFormat.kt`, `util/DateFormat.kt`).
- Приватность: все данные строго локальные (единственный сетевой вызов — API ФНС по QR чека). На `MainActivity` сохранять `FLAG_SECURE`.
- БД: Room + SQLCipher, единственный экземпляр `CentsortDatabase` — `@Singleton` через Hilt, доступ к БД только через DAO/репозитории, никогда напрямую из UI.
- Можешь редактировать `AndroidManifest.xml` и Gradle-файлы при необходимости. Перед завершением задачи проверяй сборку командой `.\gradlew.bat compileDebugKotlin`.
- Для управления эмулятором и проверки логов используй `$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe` (так как `adb` не в системном `PATH`).
- После крупных изменений UI или фоновой логики проверяй установку и запуск на эмуляторе (`.\gradlew.bat installDebug` + запуск `com.centsort.app/.MainActivity` + проверка `adb logcat -d` на отсутствие `FATAL EXCEPTION`).
- Релизы: `assembleRelease` собирает ABI-splits (`app-arm64-v8a-release.apk`, `app-armeabi-v7a-release.apk`, `app-x86_64-release.apk`) — в GitHub Release прикреплять все три. Описание релиза с кириллицей формировать только файлом UTF-8 без BOM (`[System.IO.File]::WriteAllText(..., [System.Text.UTF8Encoding]::new($false))`) и передавать через `--notes-file` / `--data-binary @file` — никогда не через строковые аргументы PowerShell.
