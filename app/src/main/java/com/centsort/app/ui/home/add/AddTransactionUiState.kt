package com.centsort.app.ui.home.add

import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Category

data class AddTransactionUiState(
    val type: TransactionType = TransactionType.EXPENSE,
    val amountInput: String = "",
    val amountKopecks: Long? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: String = "",
    val dateEpochDay: Long = com.centsort.app.util.todayEpochDay(),
    val note: String = "",
    val canSave: Boolean = false,
    val isSaving: Boolean = false,
    val editingTransactionId: String? = null
)
