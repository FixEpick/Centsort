package com.centsort.app.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.datastore.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PinEnterUiState(
    val input: String = "",
    val errorRes: Int? = null,
    val isVerifying: Boolean = false
)

@HiltViewModel
class PinEnterViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(PinEnterUiState())
    val uiState: StateFlow<PinEnterUiState> = _uiState.asStateFlow()

    private val _unlocked = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unlocked: SharedFlow<Unit> = _unlocked.asSharedFlow()

    private val _prefs = MutableStateFlow<UserPreferences?>(null)
    val prefs: StateFlow<UserPreferences?> = _prefs.asStateFlow()

    init {
        viewModelScope.launch {
            settingsDataStore.userPreferences.collect { _prefs.value = it }
        }
    }

    fun onInputChange(pin: String) {
        val digits = pin.filter { it.isDigit() }.take(6)
        _uiState.value = _uiState.value.copy(input = digits, errorRes = null)
        if (digits.length == 6) verify(digits)
    }

    fun onSubmit() {
        val input = _uiState.value.input
        if (input.length in 4..6) verify(input)
    }

    fun verify(pin: String) {
        val state = _uiState.value
        if (state.isVerifying) return
        val stored = _prefs.value?.pinHash ?: return
        _uiState.value = state.copy(isVerifying = true, errorRes = null)
        viewModelScope.launch {
            val ok = PinHasher.verify(pin, stored)
            if (ok) {
                _unlocked.tryEmit(Unit)
            } else {
                _uiState.value = _uiState.value.copy(
                    input = "",
                    errorRes = com.centsort.app.R.string.pin_error_wrong,
                    isVerifying = false
                )
            }
        }
    }

    fun onBiometricSuccess() {
        viewModelScope.launch { _unlocked.tryEmit(Unit) }
    }
}
