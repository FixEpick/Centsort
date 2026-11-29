---
name: compose-screen
description: Правила создания экранов на Jetpack Compose + Material 3 + Hilt ViewModel в проекте Centsort. Использовать при создании или изменении любого UI-экрана.
---

# Compose Screen (Centsort)

Стек: Kotlin, Jetpack Compose (Material 3), Hilt, Navigation Compose.

## Обязательные правила

1. **Никакого хардкода текста.** Весь пользовательский текст — только через `stringResource(R.string.xxx)`. Строки добавляются в ОБА файла:
   - `app/src/main/res/values/strings.xml` (английский)
   - `app/src/main/res/values-ru/strings.xml` (русский)
   - Имена строк — snake_case с префиксом экрана: `settings_...`, `home_...`, `scan_...`.

2. **ViewModel:**
   - `@HiltViewModel class XxxViewModel @Inject constructor(...) : ViewModel()`
   - UI-состояние — `data class XxxUiState` в отдельном файле `XxxUiState.kt`.
   - Экспорт состояния: `private val _uiState = MutableStateFlow(XxxUiState())`, `val uiState: StateFlow<XxxUiState>`.
   - В composable: `val viewModel: XxxViewModel = hiltViewModel()`.
   - Бизнес-логика и корутины — только во ViewModel (`viewModelScope`), не в composable.

3. **Структура экрана** (по образцу `SettingsScreen.kt`):
   - `Scaffold` + `TopAppBar` (где уместно) + `snackbarHost`.
   - Контент — `LazyColumn`/`Column` с `padding` от Scaffold.
   - Состояние: `val uiState by viewModel.uiState.collectAsState()`.
   - Побочные эффекты — `LaunchedEffect`.

4. **Навигация:** маршруты регистрируются в `ui/navigation/CentsortNavHost.kt`; новые экраны добавляются туда, а не через прямые `Intent`.

5. **Ресурсы и форматирование:**
   - Иконки — `androidx.compose.material.icons` (core) или `CategoryIcons`/`util`.
   - Деньги — только через `util/MoneyFormat.kt` (копейки → Long, без Double/Float).
   - Даты — `util/DateFormat.kt`.

6. **Запрещено:**
   - `Text("literal")` с пользовательским текстом.
   - `Double`/`Float` для денег.
   - Прямой доступ к `CentsortDatabase`/DAO из composable — только через ViewModel/репозиторий.
   - `remember { mutableStateOf }` для данных, приходящих из ViewModel.

7. **После изменений:** запустить `.\gradlew.bat compileDebugKotlin` и исправить ошибки.
