package com.centsort.app.ui.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.centsort.app.R
import com.centsort.app.domain.model.BackupFrequency

@Composable
fun FrequencyRadioGroup(
    selected: BackupFrequency,
    onChange: (BackupFrequency) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        BackupFrequency.entries.forEach { freq ->
            val label = when (freq) {
                BackupFrequency.OFF -> stringResource(R.string.settings_backup_freq_off)
                BackupFrequency.WEEKLY -> stringResource(R.string.settings_backup_freq_weekly)
                BackupFrequency.MONTHLY -> stringResource(R.string.settings_backup_freq_monthly)
            }
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = selected == freq,
                        onClick = { onChange(freq) }
                    ),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = selected == freq,
                    onClick = null
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}
