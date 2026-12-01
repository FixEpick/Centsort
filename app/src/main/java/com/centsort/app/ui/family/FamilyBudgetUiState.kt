package com.centsort.app.ui.family

import com.centsort.app.data.family.DiscoveredDevice
import com.centsort.app.data.family.FamilyMergeReport
import com.centsort.app.data.repository.FamilySyncMethod

data class FamilyBudgetUiState(
    val enabled: Boolean = false,
    val authorName: String = "",
    val password: String = "",
    val passwordSet: Boolean = false,
    val syncMethod: FamilySyncMethod = FamilySyncMethod.FOLDER,
    val folderUri: String? = null,
    val isSaving: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val lastReport: FamilyMergeReport? = null
)
