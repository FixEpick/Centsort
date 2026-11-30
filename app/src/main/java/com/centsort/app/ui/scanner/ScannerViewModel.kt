package com.centsort.app.ui.scanner

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.bankimport.BatchImportStore
import com.centsort.app.data.local.model.ReceiptStatus
import com.centsort.app.data.receipt.ProcessedReceipt
import com.centsort.app.data.receipt.ReceiptFileProcessor
import com.centsort.app.data.repository.ReceiptRepository
import com.centsort.app.domain.model.LineItemDraft
import com.centsort.app.ui.scanner.parser.FnsQrParser
import com.centsort.app.ui.scanner.parser.ParsedReceipt
import com.centsort.app.ui.scanner.parser.ReceiptOcrParser
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ScannerEvent {
    data class Scanned(val receiptId: String) : ScannerEvent
    data object BatchImport : ScannerEvent
}

private data class PendingRescan(
    val parsed: ParsedReceipt,
    val sellerName: String?,
    val lineItems: List<LineItemDraft>
)

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val receiptRepository: ReceiptRepository,
    private val fileProcessor: ReceiptFileProcessor,
    private val batchImportStore: BatchImportStore,
    val barcodeScanner: BarcodeScanner,
    private val textRecognizer: TextRecognizer
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState

    private val _events = Channel<ScannerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var pendingRescan: PendingRescan? = null
    private var pendingExistingId: String? = null

    fun onPermissionResult(granted: Boolean) {
        _uiState.value = _uiState.value.copy(hasCameraPermission = granted)
    }

    fun onQrDetected(qr: String) {
        if (_uiState.value.isProcessing) return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null)
        val parsed = FnsQrParser.parse(qr)
        if (parsed == null) {
            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                error = "invalid_qr"
            )
            return
        }
        handleParsedQr(parsed, sellerName = null, lineItems = emptyList())
    }

    /** Импорт чека из файла (фото / скриншот / PDF). */
    fun onFileSelected(uri: Uri) {
        if (_uiState.value.isProcessing) return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null)
        viewModelScope.launch {
            fileProcessor.process(uri)
                .onSuccess { result ->
                    when (result) {
                        is ProcessedReceipt.Qr -> handleParsedQr(
                            result.parsed,
                            result.sellerName,
                            result.lineItems
                        )
                        is ProcessedReceipt.Ocr -> createOcrDraftAndEmit(result.parsed)
                        is ProcessedReceipt.BatchHistory -> {
                            batchImportStore.operations = result.operations
                            _uiState.value = _uiState.value.copy(isProcessing = false)
                            _events.send(ScannerEvent.BatchImport)
                        }
                    }
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(
                        isProcessing = false,
                        error = "file_import_failed"
                    )
                }
        }
    }

    private fun handleParsedQr(
        parsed: ParsedReceipt,
        sellerName: String?,
        lineItems: List<LineItemDraft>
    ) {
        viewModelScope.launch {
            val existing = receiptRepository.findByFnFdFp(parsed.fn, parsed.fd, parsed.fp)
            when {
                existing == null -> createDraftAndEmit(parsed, sellerName, lineItems)
                existing.status == ReceiptStatus.DRAFT -> {
                    // Зависший черновик — удаляем и создаём заново
                    receiptRepository.deleteById(existing.id)
                    createDraftAndEmit(parsed, sellerName, lineItems)
                }
                else -> {
                    pendingRescan = PendingRescan(parsed, sellerName, lineItems)
                    pendingExistingId = existing.id
                    _uiState.value = _uiState.value.copy(
                        isProcessing = false,
                        showDuplicateDialog = true
                    )
                }
            }
        }
    }

    private suspend fun createDraftAndEmit(
        parsed: ParsedReceipt,
        sellerName: String?,
        lineItems: List<LineItemDraft>
    ) {
        receiptRepository.createDraft(parsed, sellerName, lineItems)
            .onSuccess { receiptId ->
                _events.send(ScannerEvent.Scanned(receiptId))
            }
            .onFailure {
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    error = "save_failed"
                )
            }
    }

    private suspend fun createOcrDraftAndEmit(parsed: com.centsort.app.ui.scanner.parser.ParsedOcrReceipt) {
        if (parsed.totalKopecks == null) {
            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                error = "ocr_no_total"
            )
            return
        }
        receiptRepository.createOcrDraft(parsed, parsed.lineItems)
            .onSuccess { receiptId ->
                _events.send(ScannerEvent.Scanned(receiptId))
            }
            .onFailure {
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    error = "save_failed"
                )
            }
    }

    /** «Добавить заново»: удаляем старый чек (транзакция сохранит историю, receiptId → NULL) и открываем новый черновик. */
    fun onRescanConfirm() {
        val pending = pendingRescan ?: run {
            _uiState.value = _uiState.value.copy(showDuplicateDialog = false)
            return
        }
        val existingId = pendingExistingId
        pendingRescan = null
        pendingExistingId = null
        _uiState.value = _uiState.value.copy(isProcessing = true, showDuplicateDialog = false)
        viewModelScope.launch {
            if (existingId != null) {
                receiptRepository.deleteById(existingId)
            }
            createDraftAndEmit(pending.parsed, pending.sellerName, pending.lineItems)
        }
    }

    fun onRescanCancel() {
        pendingRescan = null
        pendingExistingId = null
        _uiState.value = _uiState.value.copy(
            isProcessing = false,
            showDuplicateDialog = false
        )
    }

    /** OCR-fallback: ручной запуск по последнему кадру камеры. */
    fun onOcrFrame(bitmap: Bitmap, rotationDegrees: Int) {
        if (_uiState.value.isProcessing) return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null)
        val image = InputImage.fromBitmap(bitmap, rotationDegrees)
        textRecognizer.process(image)
            .addOnSuccessListener { visionText ->
                val parsed = ReceiptOcrParser.parse(visionText.text)
                viewModelScope.launch {
                    createOcrDraftAndEmit(parsed)
                }
            }
            .addOnFailureListener {
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    error = "ocr_failed"
                )
            }
    }

    fun onManualQr(qr: String) = onQrDetected(qr)

    fun onErrorDismissed() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
