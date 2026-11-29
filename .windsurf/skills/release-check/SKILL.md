---
name: release-check
description: Чек-лист подготовки Centsort к release-сборке — R8/ProGuard правила для SQLCipher/Hilt/Room, проверка AndroidManifest, сборка и smoke-тесты.
---

# Release Check (Centsort)

## 1. ProGuard / R8

В `app/build.gradle.kts` release-блок использует новый DSL:
```kotlin
release {
    optimization {
        enable = true
        packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
    }
}
```

Проверить/добавить `app/proguard-rules.pro` (если отсутствует — создать и подключить `proguardFiles` в release):

```proguard
# SQLCipher — нативные методы не должны обфусцироваться
-keep class net.zetetic.database.sqlcipher.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Room — сгенерированные имплементации
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * { @androidx.room.* <methods>; }
-dontwarn androidx.room.paging.**

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper
-keepclasseswithmembers class * { @dagger.hilt.android.qualifiers.* <methods>; }
-keep class * extends androidx.hilt.work.HiltWorker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }

# Kotlinx / DataStore / Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepclassmembers class * { @kotlinx.serialization.* <methods>; }

# ZXing
-keep class com.google.zxing.** { *; }
-keepclassmembers enum * { *; }

# SQLCipher native lib
-keepclasseswithmembernames class * {
    native <methods>;
}
```

## 2. AndroidManifest.xml

- [ ] `android:enableOnBackInvokedCallback="true"` присутствует.
- [ ] `android:allowBackup="true"` + `dataExtractionRules`/`backup_rules` — проверить, что SQLCipher-БД (`centsort.db`) исключена из автобэкапа (иначе зашифрованная БД без ключа бесполезна).
- [ ] `POST_NOTIFICATIONS`, `CAMERA`, `FOREGROUND_SERVICE*` permissions — только нужные.
- [ ] `WorkManagerInitializer` удалён из `InitializationProvider` (есть `tools:node="remove"`).
- [ ] Нет `android:debuggable="true"`, нет лишних `exported="true"`.
- [ ] `android:localeConfig` указывает на `locales_config.xml` (ru/en).

## 3. Код

- [ ] Нет `BuildConfig.DEBUG`-only кода в release-путях (DebugSeed уже за `isDebug`).
- [ ] `StrictMode` VmPolicy — только в debug-ветке `CentsortApp.onCreate`.
- [ ] Все строки — через `stringResource`, оба `strings.xml` синхронизированы.
- [ ] Нет `Double`/`Float` для денег.
- [ ] `versionCode`/`versionName` обновлены.

## 4. Сборка и проверка

```powershell
.\gradlew.bat compileDebugKotlin   # быстрая проверка
.\gradlew.bat assembleRelease      # release APK/AAB
```

- [ ] Release-сборка без R8-варнингов о недостающих keep-правилах.
- [ ] Установить release на устройство → проверить: запуск, PIN-lock, сканер QR, экспорт/импорт бэкапа, виджет.
- [ ] Проверить, что SQLCipher-БД открывается (нет `SQLiteException: file is not a database`).
- [ ] Проверить WorkManager: `adb shell dumpsys jobscheduler | grep centsort`.

## 5. Подпись

- [ ] Release подписан (upload key / Play App Signing).
- [ ] `applicationId` = `com.centsort.app`.

## 6. Публикация релиза

Полный цикл выпуска версии (бамп `versionCode`/`versionName`, тесты, `assembleRelease`, `apksigner verify`, GitHub Release с APK-asset для автообновления) — см. workflow `/release-update` (`.windsurf/workflows/release-update.md`).
