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

- [ ] APK существует: `app\build\outputs\apk\release\app-release.apk`.
- [ ] Подпись валидна — `apksigner verify --print-certs`:
  ```powershell
  & "$env:LOCALAPPDATA\Android\Sdk\build-tools\<ver>\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk
  ```
  SHA-256 сертификата **обязан** совпадать с `90a5584ea17e9b04fddc5714eeec370e30b884d18b3a69ef7b601a7c927fed36` — иначе обновление поверх установленного приложения не установится.
- [ ] `app\build\outputs\mapping\release\missing_rules.txt` отсутствует (иначе R8 вырезал нужные классы — см. `/release-check`).

## Шаг 4. Публикация в Git и GitHub Releases

```powershell
git add -A
git commit -m "release: vX.Y.Z"
git push origin main
```

Создать релиз (нужен `gh` CLI или GitHub API token):

```powershell
gh release create vX.Y.Z app\build\outputs\apk\release\app-release.apk --title "Centsort vX.Y.Z" --notes "<краткое описание изменений>"
```

- [ ] Тег `vX.Y.Z` (с префиксом `v` — `GitHubUpdateManager` очищает его при сравнении версий).
- [ ] `app-release.apk` прикреплён как asset — именно по `.apk` в `assets[].browser_download_url` приложение определяет наличие обновления и скачивает его.
- [ ] Без `gh`: создать релиз через API `POST /repos/FixEpick/Centsort/releases`, затем загрузить asset `POST https://uploads.github.com/repos/FixEpick/Centsort/releases/{id}/assets?name=app-release.apk` с `Content-Type: application/vnd.android.package-archive`.

## Шаг 5. Финальный отчёт

Вывести пользователю:

- Ссылку на релиз: `https://github.com/FixEpick/Centsort/releases/tag/vX.Y.Z`
- Подтверждение: старые версии увидят обновление через «О приложении → Проверить обновления» или тихую проверку при запуске (не чаще 1 раза/24ч).
- Напоминание: если подпись отличается от `90a5584e…fed36` — обновление у пользователей не сработает, нужен тот же `centsort-release.jks`.

## Важно

- Никогда не коммитить `local.properties`, `app/centsort-release.jks`, пароли.
- Резервная копия ключа: `C:\Users\vadim\Desktop\centsort-release-backup\` (jks + credentials.txt).
- APK в релизе должен быть именно `app-release.apk` (подписанный релизным ключом, не debug).
