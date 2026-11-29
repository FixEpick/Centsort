package com.centsort.app.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.datastore.SettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PinSetupStep { ENTER, CONFIRM }

data class PinSetupUiState(
    val step: PinSetupStep = PinSetupStep.ENTER,
    val input: String = "",
    val firstPin: String = "",
    val errorRes: Int? = null,
    val isSaving: Boolean = false
)

@HiltViewModel
class PinSetupViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(PinSetupUiState())
    val uiState: StateFlow<PinSetupUiState> = _uiState.asStateFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved: SharedFlow<Unit> = _saved.asSharedFlow()

    fun onInputChange(pin: String) {
        val digits = pin.filter { it.isDigit() }.take(6)
        _uiState.value = _uiState.value.copy(input = digits, errorRes = null)
    }

    fun onSubmit() {
        val state = _uiState.value
        val pin = state.input
        if (pin.length !in 4..6) {
            _uiState.value = state.copy(errorRes = com.centsort.app.R.string.pin_error_length)
            return
        }
        when (state.step) {
            PinSetupStep.ENTER -> {
                _uiState.value = state.copy(
                    step = PinSetupStep.CONFIRM,
                    firstPin = pin,
                    input = ""
                )
            }
            PinSetupStep.CONFIRM -> {
                if (pin != state.firstPin) {
                    _uiState.value = state.copy(
                        errorRes = com.centsort.app.R.string.pin_error_mismatch,
                        input = ""
                    )
                    return
                }
                if (state.isSaving) return
                _uiState.value = state.copy(isSaving = true)
                viewModelScope.launch {
                    settingsDataStore.setPinHash(PinHasher.hash(pin))
                    _saved.tryEmit(Unit)
                }
            }
        }
    }
}
