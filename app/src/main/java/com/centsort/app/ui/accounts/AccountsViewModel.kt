package com.centsort.app.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.R
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.AccountType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val showArchived = MutableStateFlow(false)
    private val dialog = MutableStateFlow<AccountDialog?>(null)
    private val errorRes = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<AccountsUiState> =
        accountRepository.observeAll()
            .combine(showArchived) { list, archived ->
                val filtered = if (archived) list else list.filter { !it.isArchived }
                val totalBalance = list.filter { !it.isArchived }.sumOf { it.currentBalanceKopecks }
                AccountsUiState(
                    accounts = filtered,
                    showArchived = archived,
                    totalBalanceKopecks = totalBalance
                )
            }
            .combine(dialog) { state, d -> state.copy(dialog = d) }
            .combine(errorRes) { state, e -> state.copy(errorRes = e) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                AccountsUiState()
            )

    fun onToggleArchived(show: Boolean) {
        showArchived.value = show
    }

    fun onCreateClick() {
        errorRes.value = null
        dialog.value = AccountDialog.Create
    }

    fun onEditClick(account: Account) {
        errorRes.value = null
        dialog.value = AccountDialog.Edit(account)
    }

    fun onDialogDismiss() {
        dialog.value = null
        errorRes.value = null
    }

    fun onSave(
        name: String,
        type: AccountType,
        initialBalanceKopecks: Long,
        color: Long,
        icon: String,
        isShared: Boolean = true
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = dialog.value
            val result = when (current) {
                is AccountDialog.Create -> accountRepository.create(
                    name = trimmed,
                    type = type,
                    initialBalanceKopecks = initialBalanceKopecks,
                    color = color,
                    icon = icon,
                    isShared = isShared
                )
                is AccountDialog.Edit -> {
                    val updated = current.account.copy(
                        name = trimmed,
                        type = type,
                        initialBalanceKopecks = initialBalanceKopecks,
                        color = color,
                        icon = icon,
                        isShared = isShared
                    )
                    accountRepository.update(updated).map { updated }
                }
                null -> return@launch
            }
            result.onSuccess {
                dialog.value = null
                errorRes.value = null
            }.onFailure { e ->
                android.util.Log.w("AccountsVM", "save failed", e)
            }
        }
    }

    fun onArchive(id: String) {
        viewModelScope.launch {
            accountRepository.archive(id)
                .onFailure { android.util.Log.w("AccountsVM", "archive failed", it) }
        }
    }

    fun onUnarchive(id: String) {
        viewModelScope.launch {
            accountRepository.unarchive(id)
                .onFailure { android.util.Log.w("AccountsVM", "unarchive failed", it) }
        }
    }
}
