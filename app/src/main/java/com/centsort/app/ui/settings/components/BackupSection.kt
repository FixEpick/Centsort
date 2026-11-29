package com.centsort.app.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.data.datastore.BackupSettings
import com.centsort.app.domain.model.BackupFrequency
import com.centsort.app.util.formatEpochMillis
import java.util.Locale

@Composable
fun BackupSection(
    settings: BackupSettings,
    isExporting: Boolean,
    onPickFolder: () -> Unit,
    onClearFolder: () -> Unit,
    onFrequencyChange: (BackupFrequency) -> Unit,
    onBackupNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Backup folder
        SettingsRow(
            title = stringResource(R.string.settings_backup_folder),
            subtitle = settings.folderUri
                ?.let { stringResource(R.string.settings_backup_folder_set) }
                ?: stringResource(R.string.settings_backup_folder_not_set)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPickFolder) {
                    Text(stringResource(R.string.settings_backup_folder_pick))
                }
                if (settings.folderUri != null) {
                    TextButton(onClick = onClearFolder) {
                        Text(stringResource(R.string.settings_backup_folder_clear))
                    }
                }
            }
        }

        // Frequency
        Column {
            Text(
                text = stringResource(R.string.settings_backup_frequency),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FrequencyRadioGroup(
                selected = settings.frequency,
                onChange = onFrequencyChange
            )
        }

        // Last backup
        SettingsRow(
            title = stringResource(R.string.settings_last_backup),
            subtitle = settings.lastBackupAt
                ?.let { formatEpochMillis(it, Locale.getDefault()) }
                ?: stringResource(R.string.settings_last_backup_never)
        ) {
            Button(
                onClick = onBackupNow,
                enabled = settings.folderUri != null && !isExporting
            ) {
                Text(stringResource(R.string.settings_backup_now))
            }
        }
    }
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    action: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            action()
        }
    }
}
