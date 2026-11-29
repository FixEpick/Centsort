package com.centsort.app.ui.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.data.backup.ImportMode
import com.centsort.app.data.backup.ImportPreview
import com.centsort.app.util.formatEpochMillis
import java.util.Locale

private val TABLE_ORDER = listOf(
    "categories" to R.string.settings_import_col_categories,
    "transactions" to R.string.settings_import_col_transactions,
    "receipts" to R.string.settings_import_col_receipts,
    "line_items" to R.string.settings_import_col_line_items,
    "budgets" to R.string.settings_import_col_budgets
)

@Composable
fun ImportPreviewDialog(
    preview: ImportPreview,
    isApplying: Boolean,
    onConfirm: (ImportMode) -> Unit,
    onDismiss: () -> Unit
) {
    var showReplaceConfirm by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }

    val totalNew = preview.counts.values.sumOf { it.newRows }
    val canImport = totalNew > 0 || preview.errors.isEmpty()

    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        title = { Text(stringResource(R.string.settings_import_preview_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_import_preview_meta,
                        formatEpochMillis(preview.meta.exportedAt, Locale.getDefault()),
                        preview.meta.schemaVersion
                    ),
                    style = MaterialTheme.typography.bodySmall
                )

                // Header row
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.settings_import_col_table),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(2f)
                    )
                    Text(
                        text = stringResource(R.string.settings_import_col_new),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.settings_import_col_dup),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.settings_import_col_err),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                }

                TABLE_ORDER.forEach { (key, labelRes) ->
                    val tp = preview.counts[key] ?: return@forEach
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(2f)
                        )
                        Text(
                            text = tp.newRows.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = tp.duplicateRows.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = tp.errorRows.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (preview.errors.isNotEmpty()) {
                    TextButton(onClick = { showErrors = !showErrors }) {
                        Text(
                            stringResource(
                                R.string.settings_import_errors_expand,
                                preview.errors.size
                            )
                        )
                    }
                    if (showErrors) {
                        preview.errors.take(5).forEach { err ->
                            Text(
                                text = "${err.file}:${err.line} — ${err.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onConfirm(ImportMode.MERGE) },
                    enabled = canImport && !isApplying
                ) {
                    Text(stringResource(R.string.settings_import_mode_merge))
                }
                Button(
                    onClick = { showReplaceConfirm = true },
                    enabled = canImport && !isApplying
                ) {
                    Text(stringResource(R.string.settings_import_mode_replace))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isApplying) {
                Text(stringResource(R.string.settings_import_cancel))
            }
        }
    )

    if (showReplaceConfirm) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            title = { Text(stringResource(R.string.settings_import_mode_replace)) },
            text = { Text(stringResource(R.string.settings_import_replace_confirm)) },
            confirmButton = {
                Button(onClick = {
                    showReplaceConfirm = false
                    onConfirm(ImportMode.REPLACE)
                }) {
                    Text(stringResource(R.string.settings_import_replace_confirm_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirm = false }) {
                    Text(stringResource(R.string.settings_import_cancel))
                }
            }
        )
    }
}
