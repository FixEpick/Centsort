package com.centsort.app.ui.quickadd

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.domain.model.Transaction
import com.centsort.app.util.parseToKopecksOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickAddUiState())
    val uiState: StateFlow<QuickAddUiState> = _uiState.asStateFlow()

    private val selectedType = MutableStateFlow(TransactionType.EXPENSE)

    init {
        viewModelScope.launch {
            accountRepository.observeActive().collect { accounts ->
                _uiState.update { state ->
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
                        TransactionType.EXPENSE -> CategoryType.EXPENSE
                        TransactionType.INCOME -> CategoryType.INCOME
                    }
                    categoryRepository.observeActiveByType(categoryType)
                }
                .collect { categories ->
                    _uiState.update { state ->
                        val stillValid = state.selectedCategoryId
                            ?.let { id -> categories.any { it.id == id } } ?: false
                        val newSelectedId = if (stillValid) {
                            state.selectedCategoryId
                        } else {
                            categories.firstOrNull()?.id
                        }
                        state.copy(
                            categories = categories,
                            selectedCategoryId = newSelectedId
                        ).withCanSave()
                    }
                }
        }
    }

    fun setInitialType(type: TransactionType) {
        if (_uiState.value.type != type) {
            onTypeChange(type)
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

    fun onKeypadDigit(digit: String) {
        _uiState.update { state ->
            val current = state.amountInput
            // Prevent leading zeros except for "0" itself
            val newInput = if (current == "0" && digit != "0") digit else current + digit
            state.copy(
                amountInput = newInput,
                amountKopecks = parseToKopecksOrNull(newInput)
            ).withCanSave()
        }
    }

    fun onKeypadDecimal() {
        _uiState.update { state ->
            val current = state.amountInput
            // Only add decimal separator if not already present and input is not empty
            val newInput = if (current.isEmpty() || current.contains(',') || current.contains('.')) {
                current
            } else {
                current + ","
            }
            state.copy(
                amountInput = newInput,
                amountKopecks = parseToKopecksOrNull(newInput)
            ).withCanSave()
        }
    }

    fun onKeypadBackspace() {
        _uiState.update { state ->
            val current = state.amountInput
            val newInput = if (current.isNotEmpty()) current.dropLast(1) else ""
            state.copy(
                amountInput = newInput,
                amountKopecks = parseToKopecksOrNull(newInput)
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

    fun save() {
        val state = _uiState.value
        val amount = state.amountKopecks ?: return
        val categoryId = state.selectedCategoryId ?: return
        val category = state.categories.firstOrNull { it.id == categoryId } ?: return
        val accountId = state.selectedAccountId.takeIf { it.isNotBlank() }
            ?: CentsortDatabase.DEFAULT_ACCOUNT_ID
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
                        note = null,
                        source = TransactionSource.MANUAL,
                        receiptId = null,
                        accountId = accountId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }.onSuccess {
                _uiState.update { it.copy(saved = true, isSaving = false) }
            }.onFailure {
                _uiState.update { s ->
                    s.copy(isSaving = false, errorRes = com.centsort.app.R.string.draft_save_failed).withCanSave()
                }
            }
        }
    }

    private fun QuickAddUiState.withCanSave(): QuickAddUiState =
        copy(canSave = amountKopecks != null && selectedCategoryId != null && selectedAccountId.isNotBlank() && !isSaving)
}
