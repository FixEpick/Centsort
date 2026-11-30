---
description: Полный цикл выпуска новой версии Centsort — бамп версии, тесты, подписанный release APK, GitHub Release с автообновлением.
---

# Release Update (Centsort)

Пошаговый сценарий выпуска версии `vX.Y.Z` в репозиторий `FixEpick/Centsort`.
Запуск: `/release-update` (версию уточнить у пользователя или определить по changelog).

## Шаг 1. Проверка версии

- Уточнить у пользователя целевую версию (`1.0.1` patch / `1.1.0` minor / `2.0.0` major). Если не указана — спросить.
- В `app/build.gradle.kts` (`defaultConfig`):
  - `versionName = "X.Y.Z"` — новая версия.
  - `versionCode` — увеличить на `+1` (обязательно оба значения!).
- Убедиться, что `signingConfigs.release` настроен (берёт `RELEASE_*` из `local.properties`, fallback без подписи).

## Шаг 2. Контроль качества

- [ ] Локализация: `values/strings.xml` и `values-ru/strings.xml` содержат одинаковый набор ключей (все новые строки добавлены в оба файла).
- [ ] `git status` — нет `local.properties`, `*.jks`, `*.keystore`, `.idea/` (проверить `git check-ignore`).
- [ ] Прогнать тесты: `.\gradlew.bat testDebugUnitTest` — все зелёные.

## Шаг 3. Сборка подписанного Release APK

```powershell
.\gradlew.bat assembleRelease
```

- [ ] APK Splits по ABI (`splits.abi` в `build.gradle.kts`): релиз содержит **три** APK в `app\build\outputs\apk\release\`:
  - `app-arm64-v8a-release.apk` — современные телефоны/планшеты;
  - `app-armeabi-v7a-release.apk` — старые 32-битные устройства;
  - `app-x86_64-release.apk` — эмуляторы на ПК.
  Универсального `app-release.apk` **нет** (`isUniversalApk = false`) — это нормально.
- [ ] Подпись валидна для **каждого** APK — `apksigner verify --print-certs`:
  ```powershell
  & "$env:LOCALAPPDATA\Android\Sdk\build-tools\<ver>\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-arm64-v8a-release.apk
  ```
  SHA-256 сертификата **обязан** совпадать с `90a5584ea17e9b04fddc5714eeec370e30b884d18b3a69ef7b601a7c927fed36` — иначе обновление поверх установленного приложения не установится.
- [ ] `app\build\outputs\mapping\release\missing_rules.txt` отсутствует (иначе R8 вырезал нужные классы — см. `/release-check`).

## Шаг 4. Публикация в Git и GitHub Releases

```powershell
git add -A
git commit -m "release: vX.Y.Z"
git push origin main
```

Создать релиз (нужен `gh` CLI или GitHub API token). **Все три split-APK прикрепляются как assets** — `GitHubUpdateManager` сам выбирает файл под `Build.SUPPORTED_ABIS` устройства (fallback — универсальный `app-release.apk`, если он есть в релизе).

```powershell
gh release create vX.Y.Z `
  app\build\outputs\apk\release\app-arm64-v8a-release.apk `
  app\build\outputs\apk\release\app-armeabi-v7a-release.apk `
  app\build\outputs\apk\release\app-x86_64-release.apk `
  --title "Centsort vX.Y.Z" --notes-file release-notes.md
```

- [ ] Тег `vX.Y.Z` (с префиксом `v` — `GitHubUpdateManager` очищает его при сравнении версий).
- [ ] Все `.apk` прикреплены как assets — приложение определяет наличие обновления по `.apk` в `assets[].browser_download_url` и скачивает файл, подходящий под ABI устройства.
- [ ] Без `gh`: создать релиз через API `POST /repos/FixEpick/Centsort/releases`, затем загрузить каждый asset `POST https://uploads.github.com/repos/FixEpick/Centsort/releases/{id}/assets?name=<file>.apk` с `Content-Type: application/vnd.android.package-archive`.

### Кодировка описания релиза (ОБЯЗАТЕЛЬНО)

**Никогда** не передавать русский текст через строковые аргументы (`--notes "..."`) — PowerShell в Windows ломает кириллицу в `??????`. Описание формируется файлом строго в **UTF-8 без BOM**:

```powershell
$notes = @'
<текст описания на русском>
'@
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText("$PWD\release-notes.md", $notes, $utf8NoBom)
# затем --notes-file release-notes.md  (или --data-binary @payload.json для API)
Remove-Item release-notes.md
```

Для GitHub API тело запроса тоже писать в файл UTF-8 без BOM (`{"body": "..."}` через `ConvertTo-Json`) и передавать `curl.exe --data-binary "@file.json"`. После публикации временные файлы удалить.

### Шаблон описания релиза

В конец описания каждого релиза добавлять блок «Установка и обновление» (сохраняя список изменений):

```markdown
### Установка и обновление
- **Обновление с предыдущих версий**: скачайте APK вручную из раздела **Assets** ниже и установите **поверх установленной версии (не удаляя приложение)** — все счета, категории и зашифрованная база данных сохранятся.
- **Какой файл выбрать**:
  - `app-arm64-v8a-release.apk` — для большинства современных Android-смартфонов (рекомендуется)
  - `app-armeabi-v7a-release.apk` — для старых 32-битных устройств
  - `app-x86_64-release.apk` — для эмуляторов Android на ПК
```

Для старых релизов (`v1.0.0`, `v1.1.0`), где встроенный загрузчик не качал большие APK, в начало описания добавлять предупреждение с ручной установкой `app-arm64-v8a-release.apk` поверх приложения.

## Шаг 5. Финальный отчёт

Вывести пользователю:

- Ссылку на релиз: `https://github.com/FixEpick/Centsort/releases/tag/vX.Y.Z`
- Подтверждение: старые версии увидят обновление через «О приложении → Проверить обновления» или тихую проверку при запуске (не чаще 1 раза/24ч).
- Напоминание: если подпись отличается от `90a5584e…fed36` — обновление у пользователей не сработает, нужен тот же `centsort-release.jks`.

## Важно

- Никогда не коммитить `local.properties`, `app/centsort-release.jks`, пароли.
- Резервная копия ключа: `C:\Users\vadim\Desktop\centsort-release-backup\` (jks + credentials.txt).
- APK в релизе — подписанные релизным ключом split-файлы `app-<abi>-release.apk` (не debug). Имена файлов важны: `GitHubUpdateManager` матчит ABI из имени ассета.
