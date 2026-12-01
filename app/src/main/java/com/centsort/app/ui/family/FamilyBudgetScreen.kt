package com.centsort.app.ui.family

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.centsort.app.R
import com.centsort.app.data.repository.FamilySyncMethod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyBudgetScreen(
    onBack: () -> Unit,
    viewModel: FamilyBudgetViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let { viewModel.onFolderPicked(it) } }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let { viewModel.onExportFile(it) } }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.onImportFile(it) } }

    val p2pPermissions = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    fun hasP2pPermissions(): Boolean = p2pPermissions.all {
        ContextCompat.checkSelfPermission(context, it) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    var hasNearbyPermission by remember { mutableStateOf(hasP2pPermissions()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNearbyPermission = hasP2pPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasNearbyPermission = grants.values.all { it } || hasP2pPermissions()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.family_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Включение
            Card {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.family_enable),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Switch(
                        checked = uiState.enabled,
                        onCheckedChange = { viewModel.onToggleEnabled(it) }
                    )
                }
            }

            if (uiState.enabled) {
                OutlinedTextField(
                    value = uiState.authorName,
                    onValueChange = { viewModel.onAuthorChange(it) },
                    label = { Text(stringResource(R.string.family_author)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uiState.password,
                    onValueChange = { viewModel.onPasswordChange(it) },
                    label = { Text(stringResource(R.string.family_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (uiState.authorName.isBlank() || uiState.password.isBlank()) {
                    Text(
                        text = stringResource(R.string.family_credentials_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Выбор способа обмена
                Text(
                    text = stringResource(R.string.family_method),
                    style = MaterialTheme.typography.labelLarge
                )
                listOf(FamilySyncMethod.FOLDER, FamilySyncMethod.P2P).forEach { method ->
                    val selected = uiState.syncMethod == method
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected)
                                MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.onMethodChange(method) }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(
                                    if (method == FamilySyncMethod.FOLDER)
                                        R.string.family_method_folder else R.string.family_method_p2p
                                ),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(
                                    if (method == FamilySyncMethod.FOLDER)
                                        R.string.family_method_folder_desc
                                    else R.string.family_method_p2p_desc
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                when (uiState.syncMethod) {
                    FamilySyncMethod.FOLDER -> {
                        Button(
                            onClick = { folderPicker.launch(null) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.family_pick_folder))
                        }
                        uiState.folderUri?.let {
                            Text(
                                text = stringResource(R.string.family_folder_set),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    FamilySyncMethod.P2P -> {
                        if (!hasNearbyPermission) {
                            TextButton(onClick = { permissionLauncher.launch(p2pPermissions) }) {
                                Text(stringResource(R.string.family_grant_permissions))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.onDiscover() },
                                enabled = !uiState.isSyncing && hasNearbyPermission &&
                                    uiState.authorName.isNotBlank() &&
                                    uiState.password.isNotBlank()
                            ) {
                                Text(stringResource(R.string.family_discover))
                            }
                        }
                        if (uiState.discoveredDevices.isNotEmpty()) {
                            uiState.discoveredDevices.forEach { device ->
                                Text(
                                    text = device.name,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.onSyncNow() },
                    enabled = !uiState.isSyncing &&
                        uiState.authorName.isNotBlank() &&
                        uiState.password.isNotBlank() &&
                        (uiState.syncMethod == FamilySyncMethod.P2P || uiState.folderUri != null),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            if (uiState.isSyncing) R.string.family_syncing
                            else R.string.family_sync_now
                        )
                    )
                }

                // Ручной обмен файлом
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            exportPicker.launch("centsort_family_package.bin")
                        },
                        enabled = uiState.authorName.isNotBlank() &&
                            uiState.password.isNotBlank()
                    ) {
                        Text(stringResource(R.string.family_export_file))
                    }
                    TextButton(
                        onClick = { importPicker.launch(arrayOf("*/*")) },
                        enabled = uiState.authorName.isNotBlank() &&
                            uiState.password.isNotBlank()
                    ) {
                        Text(stringResource(R.string.family_import_file))
                    }
                }

                uiState.statusMessage?.let { msg ->
                    Text(
                        text = stringResource(
                            when (msg) {
                                "saved" -> R.string.family_status_saved
                                "folder_set" -> R.string.family_status_folder_set
                                "file_exported" -> R.string.family_status_file_exported
                                "synced_changes" -> R.string.family_status_synced_changes
                                "synced_none" -> R.string.family_status_synced_none
                                "credentials_missing" -> R.string.family_credentials_hint
                                else -> R.string.family_status_error
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                uiState.lastReport?.let { rep ->
                    if (rep.totalChanges > 0) {
                        Text(
                            text = stringResource(
                                R.string.family_report,
                                rep.transactionsAdded + rep.transactionsUpdated,
                                rep.accountsAdded + rep.accountsUpdated
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
