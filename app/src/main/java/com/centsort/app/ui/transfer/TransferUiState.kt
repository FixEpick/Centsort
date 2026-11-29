package com.centsort.app.ui.transfer

import com.centsort.app.domain.model.Account
import com.centsort.app.util.todayEpochDay

data class TransferUiState(
    val accounts: List<Account> = emptyList(),
    val fromAccountId: String = "",
    val toAccountId: String = "",
    val amountInput: String = "",
    val dateEpochDay: Long = todayEpochDay(),
    val note: String = "",
    val canSave: Boolean = false,
    val errorRes: Int? = null
)
