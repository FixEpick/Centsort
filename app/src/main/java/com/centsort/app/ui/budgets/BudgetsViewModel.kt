package com.centsort.app.ui.budgets

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.repository.BudgetRepository
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.util.parseToKopecksOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

private const val MAX_LIMIT_KOPECKS = 10_000_000_000L // 100 000 000.00 ₽

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BudgetsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    private val yearMonth = MutableStateFlow(
        YearMonth.of(
            savedStateHandle.get<String>("year")?.toIntOrNull() ?: YearMonth.now().year,
            savedStateHandle.get<String>("month")?.toIntOrNull() ?: YearMonth.now().monthValue
        )
    )

    private val dialog = MutableStateFlow<BudgetRowUi?>(null)

    val uiState: StateFlow<BudgetsUiState> = yearMonth
        .flatMapLatest { month ->
            val startDay = month.atDay(1).toEpochDay()
            val endDay = month.atEndOfMonth().toEpochDay()
            combine(
                categoryRepository.observeActiveByType(CategoryType.EXPENSE),
                budgetRepository.observeByMonth(month.year, month.monthValue),
                transactionRepository.observeSumByCategoryBetween(
                    TransactionType.EXPENSE, startDay, endDay
                )
            ) { categories, budgets, sums ->
                Triple(categories, budgets, sums.associate { it.categoryId to it.total })
            }
        }
        .combine(yearMonth) { data, month ->
            val (categories, budgets, sums) = data
            val budgetsByCategory = budgets.associateBy { it.categoryId }
            val rows = categories.map { category ->
                val budget = budgetsByCategory[category.id]
                BudgetRowUi(
                    category = category,
                    budgetId = budget?.id,
                    limitKopecks = budget?.limitKopecks,
                    spentKopecks = sums[category.id] ?: 0L,
                    notifyOnExceed = budget?.notifyOnExceed ?: true
                )
            }
            BudgetsUiState(yearMonth = month, rows = rows)
        }
        .combine(dialog) { state, d -> state.copy(dialog = d) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            BudgetsUiState()
        )

    fun onPreviousMonth() {
        yearMonth.value = yearMonth.value.minusMonths(1)
    }

    fun onNextMonth() {
        yearMonth.value = yearMonth.value.plusMonths(1)
    }

    fun onEditRow(row: BudgetRowUi) {
        dialog.value = row
    }

    fun onDismissDialog() {
        dialog.value = null
    }

    fun onSave(row: BudgetRowUi, limitInput: String, notifyOnExceed: Boolean) {
        val limit = parseToKopecksOrNull(limitInput) ?: return
        if (limit <= 0 || limit > MAX_LIMIT_KOPECKS) return
        val month = yearMonth.value
        viewModelScope.launch {
            budgetRepository.upsert(
                categoryId = row.category.id,
                year = month.year,
                month = month.monthValue,
                limitKopecks = limit,
                notifyOnExceed = notifyOnExceed
            ).onSuccess {
                dialog.value = null
            }.onFailure {
                android.util.Log.w("BudgetsVM", "upsert failed", it)
            }
        }
    }

    fun onDelete(row: BudgetRowUi) {
        val id = row.budgetId ?: return
        viewModelScope.launch {
            budgetRepository.deleteById(id)
                .onSuccess { dialog.value = null }
                .onFailure { android.util.Log.w("BudgetsVM", "delete failed", it) }
        }
    }
}
