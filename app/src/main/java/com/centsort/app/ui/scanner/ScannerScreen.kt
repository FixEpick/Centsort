package com.centsort.app.ui.scanner

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.centsort.app.BuildConfig
import com.centsort.app.R
import com.centsort.app.ui.scanner.components.CameraPreview
import com.centsort.app.ui.scanner.components.PermissionRequest
import androidx.core.content.ContextCompat

@Composable
fun ScannerScreen(
    onScanned: (String) -> Unit,
    onCancel: () -> Unit,
    onBatchImport: () -> Unit = {},
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualQr by remember { mutableStateOf("") }
    var latestFrame by remember { mutableStateOf<Pair<android.graphics.Bitmap, Int>?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPermissionResult(granted) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::onFileSelected) }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionResult(granted)
        if (!granted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                viewModel.onPermissionResult(granted)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ScannerEvent.Scanned -> onScanned(event.receiptId)
                ScannerEvent.BatchImport -> onBatchImport()
            }
        }
    }

    LaunchedEffect(uiState.error) {
        val error = uiState.error ?: return@LaunchedEffect
        val message = when (error) {
            "invalid_qr" -> context.getString(R.string.scan_invalid_qr)
            "ocr_no_total" -> context.getString(R.string.scan_ocr_no_total)
            "ocr_failed" -> context.getString(R.string.scan_ocr_failed)
            "file_import_failed" -> context.getString(R.string.scan_file_import_failed)
            else -> context.getString(R.string.scan_save_failed)
        }
        snackbarHostState.showSnackbar(message)
        viewModel.onErrorDismissed()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (uiState.hasCameraPermission) {
                CameraPreview(
                    scanner = viewModel.barcodeScanner,
                    onQr = viewModel::onQrDetected,
                    torchEnabled = torchOn,
                    onFrame = { bmp, rot ->
                        // Освобождаем предыдущий кадр, если он не используется OCR
                        val prev = latestFrame
                        latestFrame = bmp to rot
                        if (!viewModel.uiState.value.isProcessing) {
                            prev?.first?.recycle()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                PermissionRequest(modifier = Modifier.fillMaxSize())
            }

            if (BuildConfig.DEBUG) {
                TextButton(
                    onClick = { showManualDialog = true },
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.scan_debug_manual),
                        color = Color.White
                    )
                }
            }

            IconButton(
                onClick = { torchOn = !torchOn },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 48.dp, end = 8.dp)
            ) {
                Icon(
                    imageVector = FlashlightIcon,
                    contentDescription = stringResource(R.string.scan_torch),
                    tint = if (torchOn) Color(0xFFFFD54F) else Color.White
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
            ) {
                if (uiState.isProcessing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.scan_processing),
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.scan_status_hint),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(
                    onClick = {
                        val frame = latestFrame
                        if (frame != null) {
                            viewModel.onOcrFrame(frame.first, frame.second)
                        } else {
                            viewModel.onErrorDismissed()
                        }
                    },
                    enabled = !uiState.isProcessing
                ) {
                    Text(
                        text = stringResource(R.string.scan_ocr_button),
                        color = Color.White
                    )
                }
                TextButton(
                    onClick = {
                        filePicker.launch(arrayOf("image/*", "application/pdf"))
                    },
                    enabled = !uiState.isProcessing
                ) {
                    Text(
                        text = stringResource(R.string.scan_file_button),
                        color = Color.White
                    )
                }
            }

            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopStart)
                    .padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.scan_cancel),
                    color = Color.White
                )
            }
        }
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text(stringResource(R.string.scan_debug_manual)) },
            text = {
                OutlinedTextField(
                    value = manualQr,
                    onValueChange = { manualQr = it },
                    label = { Text(stringResource(R.string.scan_debug_manual_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (manualQr.isNotBlank()) {
                            viewModel.onManualQr(manualQr)
                        }
                        showManualDialog = false
                    }
                ) {
                    Text(stringResource(R.string.scan_debug_check))
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (uiState.showDuplicateDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onRescanCancel() },
            title = { Text(stringResource(R.string.scan_duplicate_title)) },
            text = { Text(stringResource(R.string.scan_duplicate_message)) },
            confirmButton = {
                TextButton(onClick = { viewModel.onRescanConfirm() }) {
                    Text(stringResource(R.string.scan_duplicate_rescan))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onRescanCancel() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private val FlashlightIcon: ImageVector = ImageVector.Builder(
    name = "Flashlight",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).path(
    fill = SolidColor(Color.White)
) {
    // head
    moveTo(8f, 2f)
    lineTo(16f, 2f)
    lineTo(16f, 6f)
    lineTo(8f, 6f)
    close()
    // body
    moveTo(9f, 6f)
    lineTo(15f, 6f)
    lineTo(16f, 18f)
    lineTo(8f, 18f)
    close()
}.build()
