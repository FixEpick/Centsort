package com.centsort.app.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.centsort.app.R
import com.centsort.app.update.UpdateBus

@Composable
fun UpdateDialog(
    update: UpdateBus.AvailableUpdate,
    viewModel: UpdateViewModel
) {
    val progress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val permissionRequired by viewModel.permissionRequired.collectAsStateWithLifecycle()
    val downloadError by viewModel.downloadError.collectAsStateWithLifecycle()
    val installReady by viewModel.installReady.collectAsStateWithLifecycle()
    val p = progress
    val downloading = p != null && p >= 0
    val failed = p == -1

    AlertDialog(
        onDismissRequest = { if (!downloading) viewModel.dismiss() },
        title = {
            Text(stringResource(R.string.update_dialog_title, update.version))
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = update.changelog,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                )
                if (downloading) {
                    LinearProgressIndicator(
                        progress = { (p ?: 0) / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.update_downloading,
                            p ?: 0
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (failed) {
                    Text(
                        text = stringResource(R.string.update_download_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    downloadError?.let { detail ->
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (permissionRequired) {
                    Text(
                        text = stringResource(R.string.update_permission_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.startDownload() },
                enabled = !downloading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Text(
                    stringResource(
                        if (installReady) R.string.update_install_now
                        else R.string.update_dialog_download
                    )
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { viewModel.dismiss() },
                enabled = !downloading
            ) {
                Text(stringResource(R.string.update_dialog_later))
            }
        }
    )
}
