---
description: Автоматическое тестирование на запущенном Android-эмуляторе (emulator-5554) — установка debug-сборки, запуск и проверка logcat на ошибки.
---

# Test on Emulator

Эмулятор: `emulator-5554` (AVD `Medium_Phone`). `adb` НЕ в системном PATH — использовать полный путь.

## Шаги

### 1. Проверить активное устройство

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
```

Должно быть `emulator-5554\tdevice`. Если устройства нет — сообщить пользователю (эмулятор не запущен).

### 2. Очистить лог

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" logcat -c
```

### 3. Собрать и установить debug-сборку

```powershell
.\gradlew.bat installDebug
```

Рабочая директория — корень проекта `C:\Users\vadim\Desktop\Proect\Centsort`.

### 4. Запустить приложение и проверить логи

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell am start -n com.centsort.app/.MainActivity
Start-Sleep -Seconds 3
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" logcat -d -s AndroidRuntime:E System.err:W com.centsort.app:E
```

**Критерии успеха:**
- `am start` → `Status: ok`.
- В logcat нет `FATAL EXCEPTION`, `AndroidRuntime`, `SQLiteException`, `Hilt`-ошибок.
- `pidof com.centsort.app` возвращает PID (приложение живо).

Если есть ошибки — разобрать stack trace, исправить, повторить с шага 3.

### 5. Инструментальные тесты (если есть)

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Запускать только если в `app/src/androidTest` есть реальные тесты (сейчас только `ExampleInstrumentedTest` — можно пропустить).

## Дополнительно (по необходимости)

- Скриншот: `& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" exec-out screencap -p > screen.png`
- Логи конкретного процесса: `adb logcat --pid=$(adb shell pidof com.centsort.app)`
- UI-дамп: `adb shell uiautomator dump /sdcard/ui.xml` + `adb pull /sdcard/ui.xml`
