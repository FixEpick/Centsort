package com.centsort.app.ui.home.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.domain.model.Transaction
import com.centsort.app.util.parseToKopecksOrNull
import com.centsort.app.util.todayEpochDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddTransactionViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddTransactionUiState())
    val uiState: StateFlow<AddTransactionUiState> = _uiState.asStateFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved: SharedFlow<Unit> = _saved.asSharedFlow()

    private val selectedType = MutableStateFlow(TransactionType.EXPENSE)
    private var editingTransaction: Transaction? = null
    private var lastCategoryId: String? = null
    private var lastCategoryType: String? = null
    private var lastAccountId: String? = null

    init {
        viewModelScope.launch {
            val (catId, catType, accId) = settingsDataStore.getLastUsedTransactionDefaults()
            lastCategoryId = catId
            lastCategoryType = catType
            lastAccountId = accId
        }
        viewModelScope.launch {
            accountRepository.observeActive().collect { accounts ->
                _uiState.update { state ->
                    // Сохраняем валидный выбор, иначе последний использованный, иначе первый счёт
                    val selAcc = state.selectedAccountId
                        .takeIf { id -> accounts.any { it.id == id } }
                        ?: lastAccountId?.takeIf { id -> accounts.any { it.id == id } }
                        ?: accounts.firstOrNull()?.id
                        ?: CentsortDatabase.DEFAULT_ACCOUNT_ID
                    state.copy(accounts = accounts, selectedAccountId = selAcc).withCanSave()
                }
            }
        }
        viewModelScope.launch {
            selectedType
                .flatMapLatest { type ->
                    val categoryType = when (type) {
                        TransactionType.EXPENSE -> com.centsort.app.data.local.model.CategoryType.EXPENSE
                        TransactionType.INCOME -> com.centsort.app.data.local.model.CategoryType.INCOME
                    }
                    categoryRepository.observeActiveByType(categoryType)
                }
                .collect { categories ->
                    _uiState.update { state ->
                        val stillValid = state.selectedCategoryId
                            ?.let { id -> categories.any { it.id == id } } ?: false
                        val fallbackCategory = lastCategoryId
                            ?.takeIf { lastCategoryType == selectedType.value.name }
                            ?.takeIf { id -> categories.any { it.id == id } }
                        state.copy(
                            categories = categories,
                            selectedCategoryId = if (stillValid) {
                                state.selectedCategoryId
                            } else if (state.editingTransactionId != null) {
                                // В режиме редактирования не сбрасываем категорию,
                                // пока список категорий не загрузится и не провалидирует её
                                state.selectedCategoryId
                            } else {
                                fallbackCategory
                            }
                        ).withCanSave()
                    }
                }
        }
    }

    fun onTypeChange(type: TransactionType) {
        selectedType.value = type
        _uiState.update { state ->
            state.copy(
                type = type,
                selectedCategoryId = null
            ).withCanSave()
        }
    }

    fun onAmountChange(input: String) {
        _uiState.update { state ->
            state.copy(
                amountInput = input,
                amountKopecks = parseToKopecksOrNull(input)
            ).withCanSave()
        }
    }

    fun onCategorySelect(categoryId: String) {
        _uiState.update { state ->
            state.copy(selectedCategoryId = categoryId).withCanSave()
        }
    }

    fun onAccountSelect(accountId: String) {
        _uiState.update { state ->
            state.copy(selectedAccountId = accountId).withCanSave()
        }
    }

    fun onDateChange(epochDay: Long) {
        _uiState.update { state -> state.copy(dateEpochDay = epochDay) }
    }

    fun onNoteChange(note: String) {
        _uiState.update { state -> state.copy(note = note) }
    }

    /** Перевод формы в режим редактирования существующей операции. */
    fun loadForEdit(transaction: Transaction) {
        editingTransaction = transaction
        selectedType.value = transaction.type
        _uiState.update { state ->
            state.copy(
                type = transaction.type,
                amountInput = java.math.BigDecimal.valueOf(transaction.amountKopecks)
                    .movePointLeft(2).stripTrailingZeros().toPlainString(),
                amountKopecks = transaction.amountKopecks,
                selectedCategoryId = transaction.categoryId,
                selectedAccountId = transaction.accountId,
                dateEpochDay = transaction.dateEpochDay,
                note = transaction.note.orEmpty(),
                editingTransactionId = transaction.id,
                isSaving = false
            ).withCanSave()
        }
    }

    fun reset() {
        editingTransaction = null
        selectedType.value = TransactionType.EXPENSE
        _uiState.update { state ->
            state.copy(
                type = TransactionType.EXPENSE,
                amountInput = "",
                amountKopecks = null,
                selectedCategoryId = null,
                note = "",
                dateEpochDay = todayEpochDay(),
                isSaving = false,
                editingTransactionId = null,
                selectedAccountId = state.accounts.firstOrNull()?.id
                    ?: state.selectedAccountId
            ).withCanSave()
        }
    }

    fun save() {
        val state = _uiState.value
        val amount = state.amountKopecks ?: return
        val categoryId = state.selectedCategoryId ?: return
        val category = state.categories.firstOrNull { it.id == categoryId } ?: return
        val accountId = state.selectedAccountId.takeIf { it.isNotBlank() } ?: com.centsort.app.data.local.CentsortDatabase.DEFAULT_ACCOUNT_ID
        if (state.isSaving) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val editing = editingTransaction
            runCatching {
                val now = System.currentTimeMillis()
                if (editing != null) {
                    transactionRepository.update(
                        editing.copy(
                            type = state.type,
                            amountKopecks = amount,
                            categoryId = categoryId,
                            categoryName = category.name,
                            categoryColor = category.color,
                            categoryIcon = category.icon,
                            dateEpochDay = state.dateEpochDay,
                            note = state.note.takeIf { it.isNotBlank() },
                            accountId = accountId,
                            updatedAt = now
                        )
                    )
                } else {
                    transactionRepository.insert(
                        Transaction(
                            id = UUID.randomUUID().toString(),
                            type = state.type,
                            amountKopecks = amount,
                            categoryId = categoryId,
                            categoryName = category.name,
                            categoryColor = category.color,
                            categoryIcon = category.icon,
                            dateEpochDay = state.dateEpochDay,
                            note = state.note.takeIf { it.isNotBlank() },
                            source = TransactionSource.MANUAL,
                            receiptId = null,
                            accountId = accountId,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }.onSuccess {
                viewModelScope.launch {
                    settingsDataStore.setLastUsedTransactionDefaults(
                        categoryId = categoryId,
                        categoryType = state.type.name,
                        accountId = accountId
                    )
                    lastCategoryId = categoryId
                    lastCategoryType = state.type.name
                    lastAccountId = accountId
                }
                reset()
                _saved.tryEmit(Unit)
            }.onFailure {
                android.util.Log.w("AddTransactionVM", "save failed", it)
                _uiState.update { s -> s.copy(isSaving = false).withCanSave() }
            }
        }
    }

    private fun AddTransactionUiState.withCanSave(): AddTransactionUiState =
        copy(canSave = amountKopecks != null && selectedCategoryId != null && selectedAccountId.isNotBlank() && !isSaving)
}
