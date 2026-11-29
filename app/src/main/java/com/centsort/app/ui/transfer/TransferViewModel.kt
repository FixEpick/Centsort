package com.centsort.app.ui.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.R
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.TransferRepository
import com.centsort.app.util.parseToKopecksOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TransferViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transferRepository: TransferRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransferUiState())
    val uiState: StateFlow<TransferUiState> = _uiState

    private val _saved = Channel<Unit>(Channel.BUFFERED)
    val saved = _saved.receiveAsFlow()

    init {
        viewModelScope.launch {
            accountRepository.observeActive().collect { accounts ->
                _uiState.update { state ->
                    val resolvedFrom = if (state.fromAccountId.isBlank() && accounts.isNotEmpty()) accounts[0].id else state.fromAccountId
                    val resolvedTo = if (state.toAccountId.isBlank() && accounts.size > 1) accounts[1].id else if (state.toAccountId.isBlank() && accounts.size == 1) accounts[0].id else state.toAccountId
                    state.copy(
                        accounts = accounts,
                        fromAccountId = resolvedFrom,
                        toAccountId = resolvedTo
                    ).withCanSave()
                }
            }
        }
    }

    fun onFromAccountChange(id: String) {
        _uiState.update { state ->
            state.copy(fromAccountId = id).withCanSave()
        }
    }

    fun onToAccountChange(id: String) {
        _uiState.update { state ->
            state.copy(toAccountId = id).withCanSave()
        }
    }

    fun onAmountChange(input: String) {
        _uiState.update { state ->
            state.copy(amountInput = input).withCanSave()
        }
    }

    fun onDateChange(epochDay: Long) {
        _uiState.update { it.copy(dateEpochDay = epochDay) }
    }

    fun onNoteChange(n: String) {
        _uiState.update { it.copy(note = n) }
    }

    fun save() {
        val state = _uiState.value
        val amount = parseToKopecksOrNull(state.amountInput) ?: return
        if (state.fromAccountId.isBlank() || state.toAccountId.isBlank() || state.fromAccountId == state.toAccountId) {
            _uiState.update { it.copy(errorRes = R.string.transfer_error_same_account) }
            return
        }
        viewModelScope.launch {
            transferRepository.create(
                fromAccountId = state.fromAccountId,
                toAccountId = state.toAccountId,
                amountKopecks = amount,
                dateEpochDay = state.dateEpochDay,
                note = state.note.ifBlank { null }
            ).onSuccess {
                _saved.send(Unit)
            }.onFailure {
                _uiState.update { it.copy(errorRes = R.string.draft_save_failed) }
            }
        }
    }

    private fun TransferUiState.withCanSave(): TransferUiState {
        val kopecks = parseToKopecksOrNull(amountInput)
        return copy(
            canSave = fromAccountId.isNotBlank() &&
                toAccountId.isNotBlank() &&
                fromAccountId != toAccountId &&
                kopecks != null && kopecks > 0
        )
    }
}
