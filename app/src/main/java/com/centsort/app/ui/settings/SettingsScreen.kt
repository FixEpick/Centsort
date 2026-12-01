package com.centsort.app.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.BuildConfig
import com.centsort.app.R
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.platform.LocalConfiguration
import com.centsort.app.domain.model.ThemeMode
import com.centsort.app.ui.security.PinSetupScreen
import com.centsort.app.ui.settings.components.BackupSection
import com.centsort.app.ui.settings.components.ImportPreviewDialog
import com.centsort.app.ui.settings.components.SettingsRow
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onAboutClick: () -> Unit = {},
    onAccountsClick: () -> Unit = {},
    onRecurringClick: () -> Unit = {},
    onGoalsClick: () -> Unit = {},
    onFamilyClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    appearanceViewModel: AppearanceViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val themeMode by appearanceViewModel.themeMode.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val currentLocale = LocalConfiguration.current.locales[0]?.language ?: "en"

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { viewModel.onExport(it) } }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.onImportPicked(it) } }

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                viewModel.onPickFolder(it)
            } catch (_: SecurityException) {
                // provider doesn't support persistable permission — still use it for this session
                viewModel.onPickFolder(it)
            }
        }
    }

    LaunchedEffect(uiState.resultMessage) {
        val resId = uiState.resultMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(resId))
        viewModel.consumeResultMessage()
    }

    LaunchedEffect(uiState.importSummary) {
        val summary = uiState.importSummary ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            context.getString(R.string.settings_import_ok, summary.first, summary.second)
        )
        viewModel.consumeResultMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_settings)) },
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionHeader(stringResource(R.string.settings_data_section))
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.settings_accounts_title),
                    subtitle = stringResource(R.string.settings_accounts_subtitle)
                ) {
                    androidx.compose.material3.OutlinedButton(onClick = onAccountsClick) {
                        Text(stringResource(R.string.settings_accounts_title))
                    }
                }
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.recurring_title),
                    subtitle = stringResource(R.string.recurring_settings_subtitle)
                ) {
                    androidx.compose.material3.OutlinedButton(onClick = onRecurringClick) {
                        Text(stringResource(R.string.recurring_title))
                    }
                }
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.goals_title),
                    subtitle = stringResource(R.string.goals_settings_subtitle)
                ) {
                    androidx.compose.material3.OutlinedButton(onClick = onGoalsClick) {
                        Text(stringResource(R.string.goals_title))
                    }
                }
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.family_title),
                    subtitle = stringResource(R.string.family_settings_subtitle)
                ) {
                    androidx.compose.material3.OutlinedButton(onClick = onFamilyClick) {
                        Text(stringResource(R.string.family_title))
                    }
                }
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.settings_export),
                    subtitle = stringResource(R.string.settings_export_desc),
                    enabled = !uiState.isExporting
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { exportLauncher.launch("backup_${LocalDate.now()}.zip") },
                        enabled = !uiState.isExporting
                    ) {
                        Text(stringResource(R.string.settings_export))
                    }
                }
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.settings_import),
                    subtitle = stringResource(R.string.settings_import_desc),
                    enabled = !uiState.isParsing && !uiState.isApplying
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/zip", "application/octet-stream")
                            )
                        },
                        enabled = !uiState.isParsing && !uiState.isApplying
                    ) {
                        Text(stringResource(R.string.settings_import))
                    }
                }
            }
            item {
                SectionHeader(stringResource(R.string.settings_backup_section))
            }
            item {
                BackupSection(
                    settings = uiState.backupSettings,
                    isExporting = uiState.isExporting,
                    onPickFolder = { folderLauncher.launch(null) },
                    onClearFolder = viewModel::onClearFolder,
                    onFrequencyChange = viewModel::onFrequencyChange,
                    onBackupNow = viewModel::onBackupNow
                )
            }
            item {
                SectionHeader(stringResource(R.string.settings_security_section))
            }
            item {
                val pinSet = uiState.userPrefs?.pinHash != null
                SettingsRow(
                    title = stringResource(
                        if (pinSet) R.string.pin_disable else R.string.pin_enable
                    ),
                    subtitle = stringResource(R.string.pin_setup_hint)
                ) {
                    if (pinSet) {
                        androidx.compose.material3.OutlinedButton(onClick = viewModel::onPinDisable) {
                            Text(stringResource(R.string.pin_disable))
                        }
                    } else {
                        androidx.compose.material3.OutlinedButton(onClick = viewModel::onPinSetupClick) {
                            Text(stringResource(R.string.pin_enable))
                        }
                    }
                }
            }
            item {
                val biometricAvailable = uiState.userPrefs?.pinHash != null
                SettingsRow(
                    title = stringResource(R.string.biometric_title),
                    subtitle = stringResource(R.string.biometric_subtitle)
                ) {
                    Switch(
                        checked = uiState.userPrefs?.biometricEnabled == true,
                        onCheckedChange = viewModel::onBiometricToggle,
                        enabled = biometricAvailable
                    )
                }
            }
            item {
                SectionHeader(stringResource(R.string.settings_insights_section))
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.settings_insights_title),
                    subtitle = stringResource(R.string.settings_insights_subtitle)
                ) {
                    Switch(
                        checked = uiState.insightsEnabled,
                        onCheckedChange = viewModel::onInsightsToggle
                    )
                }
            }
            item {
                SectionHeader(stringResource(R.string.settings_appearance_section))
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_theme_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = themeMode == mode,
                                    onClick = { appearanceViewModel.onThemeModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = ThemeMode.entries.size
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = stringResource(
                                            when (mode) {
                                                ThemeMode.LIGHT -> R.string.theme_light
                                                ThemeMode.DARK -> R.string.theme_dark
                                                ThemeMode.SYSTEM -> R.string.theme_system
                                            }
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_language_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "ru" to R.string.language_ru,
                                "en" to R.string.language_en
                            ).forEachIndexed { index, (tag, labelRes) ->
                                SegmentedButton(
                                    selected = currentLocale == tag,
                                    onClick = {
                                        AppCompatDelegate.setApplicationLocales(
                                            LocaleListCompat.forLanguageTags(tag)
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = 2
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                SectionHeader(stringResource(R.string.settings_about_section))
            }
            item {
                SettingsRow(
                    title = stringResource(R.string.about_title),
                    subtitle = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME)
                ) {
                    androidx.compose.material3.OutlinedButton(onClick = onAboutClick) {
                        Text(stringResource(R.string.about_details))
                    }
                }
            }
        }
    }

    if (uiState.showPinSetup) {
        androidx.compose.ui.window.Dialog(onDismissRequest = viewModel::onPinSetupDismiss) {
            PinSetupScreen(
                onSaved = viewModel::onPinSetupDismiss,
                onCancel = viewModel::onPinSetupDismiss
            )
        }
    }

    uiState.preview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            isApplying = uiState.isApplying,
            onConfirm = viewModel::onConfirmImport,
            onDismiss = viewModel::onCancelImport
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
}
