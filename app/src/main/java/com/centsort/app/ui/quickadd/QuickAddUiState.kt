package com.centsort.app.ui.quickadd

import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Category
import com.centsort.app.util.todayEpochDay

data class QuickAddUiState(
    val type: TransactionType = TransactionType.EXPENSE,
    val amountInput: String = "",
    val amountKopecks: Long? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: String = "",
    val dateEpochDay: Long = todayEpochDay(),
    val canSave: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val errorRes: Int? = null
)
