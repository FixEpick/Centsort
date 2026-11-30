package com.centsort.app.ui.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.RecurringPaymentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class RecurringPaymentsViewModel @Inject constructor(
    private val repository: RecurringPaymentRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecurringPaymentsUiState())
    val uiState: StateFlow<RecurringPaymentsUiState> = _uiState

    init {
        viewModelScope.launch {
            combine(
                repository.observeAll(),
                accountRepository.observeActive(),
                categoryRepository.observeByType(CategoryType.EXPENSE),
                categoryRepository.observeByType(CategoryType.INCOME)
            ) { items, accounts, expenseCats, incomeCats ->
                val catsByType = mapOf(
                    CategoryType.EXPENSE to expenseCats.filter { !it.isArchived },
                    CategoryType.INCOME to incomeCats.filter { !it.isArchived }
                )
                val monthly = items
                    .filter { it.isActive && it.type == TransactionType.EXPENSE }
                    .sumOf { monthlyEquivalent(it) }
                Triple(items, accounts to catsByType, monthly)
            }.collect { (items, pair, monthly) ->
                val (accounts, catsByType) = pair
                _uiState.update {
                    it.copy(
                        items = items,
                        accounts = accounts,
                        categoriesByType = catsByType,
                        monthlyExpenseKopecks = monthly,
                        isLoading = false
                    )
                }
            }
        }
    }

    /** Эквивалент платежа в месяц (Long, копейки). */
    private fun monthlyEquivalent(item: com.centsort.app.domain.model.RecurringPayment): Long =
        when (item.frequency) {
            RecurringFrequency.DAILY -> item.amountKopecks * 30
            RecurringFrequency.WEEKLY -> item.amountKopecks * 4
            RecurringFrequency.MONTHLY -> item.amountKopecks
            RecurringFrequency.YEARLY -> item.amountKopecks / 12
        }

    fun onToggleActive(id: String, active: Boolean) {
        viewModelScope.launch { repository.setActive(id, active) }
    }

    fun onRunNow(id: String) {
        viewModelScope.launch {
            repository.runNow(id)
        }
    }

    fun onAdd() {
        _uiState.update { it.copy(editingId = null, showEditor = true) }
    }

    fun onEdit(id: String) {
        _uiState.update { it.copy(editingId = id, showEditor = true) }
    }

    fun onEditorDismiss() {
        _uiState.update { it.copy(showEditor = false, editingId = null) }
    }

    fun onDelete(id: String) {
        viewModelScope.launch {
            repository.delete(id)
            if (_uiState.value.editingId == id) onEditorDismiss()
        }
    }

    fun save(input: RecurringPaymentInput) {
        val state = _uiState.value
        if (input.title.isBlank() || input.amountKopecks <= 0) {
            _uiState.update { it.copy(error = "invalid_input") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val now = System.currentTimeMillis()
            val existing = state.editingId?.let { repository.getById(it) }
            val entity = RecurringPaymentEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                title = input.title.trim(),
                type = input.type,
                amountKopecks = input.amountKopecks,
                accountId = input.accountId.ifBlank { CentsortDatabase.DEFAULT_ACCOUNT_ID },
                categoryId = input.categoryId,
                note = input.note?.trim()?.ifEmpty { null },
                frequency = input.frequency,
                dayOfMonth = input.dayOfMonth,
                nextRunEpochDay = input.nextRunEpochDay,
                autoCreate = input.autoCreate,
                isActive = existing?.isActive ?: true,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            if (existing == null) repository.save(entity) else repository.update(entity)
            _uiState.update {
                it.copy(isSaving = false, showEditor = false, editingId = null)
            }
        }
    }

    fun onErrorDismissed() {
        _uiState.update { it.copy(error = null) }
    }
}
