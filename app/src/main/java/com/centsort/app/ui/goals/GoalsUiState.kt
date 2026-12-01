package com.centsort.app.ui.goals

import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.SavingsGoal

data class GoalsUiState(
    val goals: List<SavingsGoal> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val isLoading: Boolean = true,
    val editingGoal: SavingsGoal? = null,
    val showCreateDialog: Boolean = false,
    val topUpGoal: SavingsGoal? = null,
    val withdrawGoal: SavingsGoal? = null,
    /** Ключ ошибки операции: "insufficient_funds" | "action_failed". */
    val errorKey: String? = null
)
