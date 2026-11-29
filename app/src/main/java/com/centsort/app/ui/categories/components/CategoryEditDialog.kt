package com.centsort.app.ui.categories.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.domain.model.Category
import com.centsort.app.ui.categories.CategoryDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditDialog(
    dialog: CategoryDialog,
    duplicateError: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, type: CategoryType, icon: String, color: Long) -> Unit
) {
    val editing = (dialog as? CategoryDialog.Edit)?.category
    var name by remember(dialog) { mutableStateOf(editing?.name ?: "") }
    var icon by remember(dialog) { mutableStateOf(editing?.icon ?: "info") }
    var color by remember(dialog) { mutableStateOf(editing?.color ?: categoryPalette.first()) }
    var type by remember(dialog) {
        mutableStateOf(editing?.type ?: CategoryType.EXPENSE)
    }

    val nameBlank = name.isBlank()
    val canSave = !nameBlank

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (editing == null) R.string.categories_add
                    else R.string.categories_edit
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.categories_name_hint)) },
                    isError = nameBlank || duplicateError,
                    supportingText = {
                        if (duplicateError) {
                            Text(stringResource(R.string.categories_duplicate))
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (editing == null) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = type == CategoryType.EXPENSE,
                            onClick = { type = CategoryType.EXPENSE },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text(stringResource(R.string.categories_tab_expense))
                        }
                        SegmentedButton(
                            selected = type == CategoryType.INCOME,
                            onClick = { type = CategoryType.INCOME },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text(stringResource(R.string.categories_tab_income))
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.categories_icon_label),
                    style = MaterialTheme.typography.labelLarge
                )
                IconPicker(selectedIcon = icon, onSelect = { icon = it })

                Text(
                    text = stringResource(R.string.categories_color_label),
                    style = MaterialTheme.typography.labelLarge
                )
                ColorPicker(selectedColor = color, onSelect = { color = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, type, icon, color) },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
