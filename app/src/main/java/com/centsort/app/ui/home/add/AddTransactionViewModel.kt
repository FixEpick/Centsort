package com.centsort.app.ui.home.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.CategoryRepository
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
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddTransactionUiState())
    val uiState: StateFlow<AddTransactionUiState> = _uiState.asStateFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved: SharedFlow<Unit> = _saved.asSharedFlow()

    private val selectedType = MutableStateFlow(TransactionType.EXPENSE)

    init {
        viewModelScope.launch {
            accountRepository.observeActive().collect { accounts ->
                _uiState.update { state ->
                    // Если счет не выбран, берем первый из списка, иначе дефолтный
                    val selAcc = if (state.selectedAccountId.isBlank()) {
                        if (accounts.isNotEmpty()) accounts[0].id else CentsortDatabase.DEFAULT_ACCOUNT_ID
                    } else state.selectedAccountId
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
                        state.copy(
                            categories = categories,
                            selectedCategoryId = if (stillValid) state.selectedCategoryId else null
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

    fun reset() {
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
            runCatching {
                val now = System.currentTimeMillis()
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
            }.onSuccess {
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
