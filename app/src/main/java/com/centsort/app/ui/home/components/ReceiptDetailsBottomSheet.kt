package com.centsort.app.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Transaction
import com.centsort.app.ui.home.ReceiptDetailsState
import com.centsort.app.util.formatEpochDay
import com.centsort.app.util.formatKopecks
import java.math.BigDecimal
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailsBottomSheet(
    state: ReceiptDetailsState,
    onDismiss: () -> Unit
) {
    val locale = Locale.getDefault()
    val transaction = state.transaction
    val receipt = state.receipt

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    text = stringResource(
                        if (receipt != null) R.string.receipt_details_title
                        else R.string.transaction_details_title
                    ),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            if (receipt != null) {
                receipt.sellerName?.takeIf { it.isNotBlank() }?.let { seller ->
                    item { DetailRow(stringResource(R.string.receipt_details_seller), seller) }
                }
                item {
                    DetailRow(
                        stringResource(R.string.receipt_details_date),
                        formatEpochDay(transaction.dateEpochDay, locale)
                    )
                }
                receipt.totalKopecks?.let { total ->
                    item {
                        DetailRow(
                            stringResource(R.string.receipt_details_total),
                            formatKopecks(total, locale)
                        )
                    }
                }
                receipt.fn?.let { fn ->
                    item { DetailRow("ФН", fn) }
                }
                receipt.fd?.let { fd ->
                    item { DetailRow("ФД", fd) }
                }
                receipt.fp?.let { fp ->
                    item { DetailRow("ФП", fp) }
                }

                if (state.lineItems.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.receipt_details_items),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(state.lineItems, key = { it.id }) { item ->
                        LineItemRow(item = item, locale = locale)
                    }
                }
            } else {
                item {
                    DetailRow(
                        stringResource(R.string.add_category_label),
                        transaction.categoryName
                    )
                }
                item {
                    DetailRow(
                        stringResource(R.string.receipt_details_total),
                        (if (transaction.type == TransactionType.INCOME) "+" else "−") +
                            formatKopecks(transaction.amountKopecks, locale)
                    )
                }
                item {
                    DetailRow(
                        stringResource(R.string.receipt_details_date),
                        formatEpochDay(transaction.dateEpochDay, locale)
                    )
                }
                transaction.note?.takeIf { it.isNotBlank() }?.let { note ->
                    item { DetailRow(stringResource(R.string.add_note_label), note) }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LineItemRow(item: LineItemEntity, locale: Locale) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val qty = BigDecimal.valueOf(item.quantityX1000)
                .movePointLeft(3)
                .stripTrailingZeros()
            if (qty.compareTo(BigDecimal.ONE) != 0) {
                Text(
                    text = "× " + qty.toPlainString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = formatKopecks(item.totalKopecks, locale),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}