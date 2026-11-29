package com.centsort.app.ui.navigation

import androidx.lifecycle.ViewModel
import com.centsort.app.ui.home.PendingDeleteBus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    pendingDeleteBus: PendingDeleteBus
) : ViewModel() {
    val pendingDelete: StateFlow<PendingDeleteBus.State?> = pendingDeleteBus.state
}
