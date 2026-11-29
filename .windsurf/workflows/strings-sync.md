---
description: Поиск захардкоженных строк в UI и синхронизация values/strings.xml + values-ru/strings.xml.
---

# Strings Sync

## Цель

Гарантировать, что весь пользовательский текст в Compose-экранах берётся из `stringResource`, а `values/strings.xml` (en) и `values-ru/strings.xml` (ru) содержат одинаковый набор ключей.

## Шаги

### 1. Найти хардкод в UI

Искать по `app/src/main/java/com/centsort/app/ui/`:

```powershell
Get-ChildItem -Recurse -Filter *.kt app\src\main\java\com\centsort\app\ui |
  Select-String -Pattern 'Text\("|text\s*=\s*"|title\s*=\s*"|label\s*=\s*"|contentDescription\s*=\s*"'
```

Также проверить `android:label`, `android:hint`, `android:contentDescription` в XML-layout'ах (если есть).

**Игнорировать:**
- Строки, которые не видит пользователь (ключи, форматы дат `DateTimeFormatter`, regex, MIME-типы `"application/zip"`).
- `stringResource(R.string.xxx)` — уже корректно.
- `BuildConfig`-константы, `Log.*` сообщения.

### 2. Для каждой найденной строки

1. Придумать имя ключа: `snake_case` с префиксом экрана (`settings_`, `home_`, `scan_`, `about_`...).
2. Добавить в `app/src/main/res/values/strings.xml` (английский текст).
3. Добавить в `app/src/main/res/values-ru/strings.xml` (русский перевод).
4. Заменить хардкод в коде на `stringResource(R.string.xxx)`.

### 3. Проверить синхронизацию ключей

Сравнить наборы `name="..."` в обоих файлах:

```powershell
$en = Select-String -Path app\src\main\res\values\strings.xml -Pattern 'name="([^"]+)"' -AllMatches |
  ForEach-Object { $_.Matches } | ForEach-Object { $_.Groups[1].Value } | Sort-Object
$ru = Select-String -Path app\src\main\res\values-ru\strings.xml -Pattern 'name="([^"]+)"' -AllMatches |
  ForEach-Object { $_.Matches } | ForEach-Object { $_.Groups[1].Value } | Sort-Object
Compare-Object $en $ru
```

`Compare-Object` должен вернуть пустой результат — иначе добавить недостающие ключи.

### 4. Проверка

```powershell
.\gradlew.bat compileDebugKotlin
```

## Формат строки

```xml
<string name="settings_export_ok">Backup exported successfully</string>
<string name="settings_export_ok">Бэкап успешно экспортирован</string>
```

## Запрещено

- `Text("literal")` с пользовательским текстом.
- Строки только в одном из файлов локализации.
- Хардкод в `contentDescription` (accessibility) — тоже через `stringResource`.
