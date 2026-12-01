package com.centsort.app.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.SavingsGoalRepository
import com.centsort.app.domain.model.SavingsGoal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepository: SavingsGoalRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val editingGoal = kotlinx.coroutines.flow.MutableStateFlow<SavingsGoal?>(null)
    private val showCreateDialog = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val topUpGoal = kotlinx.coroutines.flow.MutableStateFlow<SavingsGoal?>(null)
    private val withdrawGoal = kotlinx.coroutines.flow.MutableStateFlow<SavingsGoal?>(null)
    private val actionError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    val uiState: StateFlow<GoalsUiState> = combine(
        goalRepository.observeAll(),
        accountRepository.observeActive(),
        editingGoal,
        showCreateDialog,
        topUpGoal
    ) { goals, accounts, editing, creating, topUp ->
        GoalsUiState(
            goals = goals,
            accounts = accounts,
            isLoading = false,
            editingGoal = editing,
            showCreateDialog = creating,
            topUpGoal = topUp
        )
    }
        .combine(withdrawGoal) { state, withdraw -> state.copy(withdrawGoal = withdraw) }
        .combine(actionError) { state, error -> state.copy(errorKey = error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsUiState())

    fun onCreateClick() {
        showCreateDialog.value = true
    }

    fun onEditClick(goal: SavingsGoal) {
        editingGoal.value = goal
    }

    fun onDismissDialogs() {
        editingGoal.value = null
        showCreateDialog.value = false
        topUpGoal.value = null
        withdrawGoal.value = null
    }

    fun onTopUpClick(goal: SavingsGoal) {
        topUpGoal.value = goal
    }

    fun onWithdrawClick(goal: SavingsGoal) {
        withdrawGoal.value = goal
    }

    fun onErrorConsumed() {
        actionError.value = null
    }

    fun saveGoal(
        goal: SavingsGoal?,
        name: String,
        targetKopecks: Long,
        targetEpochDay: Long?,
        accountId: String?,
        icon: String,
        color: Long
    ) {
        viewModelScope.launch {
            if (goal == null) {
                goalRepository.create(name, targetKopecks, targetEpochDay, accountId, icon, color)
            } else {
                goalRepository.upsert(
                    goal.copy(
                        name = name,
                        targetKopecks = targetKopecks,
                        targetEpochDay = targetEpochDay,
                        accountId = accountId,
                        icon = icon,
                        color = color
                    )
                )
            }
            onDismissDialogs()
        }
    }

    fun deleteGoal(goal: SavingsGoal) {
        viewModelScope.launch {
            goalRepository.delete(goal.id)
            onDismissDialogs()
        }
    }

    fun topUp(goalId: String, amountKopecks: Long, fromAccountId: String?) {
        viewModelScope.launch {
            goalRepository.topUp(goalId, amountKopecks, fromAccountId)
                .onFailure { actionError.value = errorKeyOf(it) }
            onDismissDialogs()
        }
    }

    fun withdraw(goalId: String, amountKopecks: Long, toAccountId: String?) {
        viewModelScope.launch {
            goalRepository.withdraw(goalId, amountKopecks, toAccountId)
                .onFailure { actionError.value = errorKeyOf(it) }
            onDismissDialogs()
        }
    }

    private fun errorKeyOf(e: Throwable): String =
        if (e.message == "insufficient funds") "insufficient_funds" else "action_failed"
}
