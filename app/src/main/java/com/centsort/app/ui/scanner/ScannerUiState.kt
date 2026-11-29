package com.centsort.app.ui.scanner

data class ScannerUiState(
    val hasCameraPermission: Boolean = false,
    val isProcessing: Boolean = false,
    val error: String? = null,
    val showDuplicateDialog: Boolean = false
)
