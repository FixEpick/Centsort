package com.centsort.app.ui.accounts

import com.centsort.app.domain.model.Account

sealed interface AccountDialog {
    data object Create : AccountDialog
    data class Edit(val account: Account) : AccountDialog
}

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val showArchived: Boolean = false,
    val totalBalanceKopecks: Long = 0L,
    val dialog: AccountDialog? = null,
    val errorRes: Int? = null
)
