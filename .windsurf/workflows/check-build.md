---
description: Проверка компиляции проекта и исправление ошибок Kotlin/Compose/Hilt/Room.
---

# Check Build

## Шаги

1. **Запустить компиляцию:**
   ```powershell
   .\gradlew.bat compileDebugKotlin
   ```
   Рабочая директория — корень проекта `C:\Users\vadim\Desktop\Proect\Centsort`.

2. **Если BUILD SUCCESSFUL** — задача выполнена, сообщить пользователю.

3. **Если есть ошибки** — разобрать вывод:
   - `e: file:///...` — ошибки компиляции Kotlin (синтаксис, типы, unresolved references).
   - `w: file:///...` — предупреждения (не блокируют, но стоит отметить).
   - Ошибки KSP/Room — обычно в `kspDebugKotlin` (неверные `@Query`, отсутствующие схемы).
   - Ошибки Hilt — unresolved dependencies, отсутствующие `@Inject constructor`.

4. **Исправить ошибки** в исходниках (не в build-файлах, если можно избежать).

5. **Повторить** `compileDebugKotlin` до `BUILD SUCCESSFUL`.

## Типичные причины ошибок в этом проекте

- `stringResource(R.string.xxx)` — строка отсутствует в `strings.xml` → добавить в оба файла.
- Room: изменение entity без миграции → см. skill `room-migration`.
- Hilt: новый `@Inject constructor` без `@Singleton`/scope → проверить `di/` модули.
- Compose: `collectAsState()` на `StateFlow` — нужен `androidx.compose.runtime.collectAsState`.
- `Double`/`Float` для денег — заменить на `Long` (копейки).

## После успешной сборки

Кратко отчитаться: что было исправлено, итоговый статус `BUILD SUCCESSFUL`.
