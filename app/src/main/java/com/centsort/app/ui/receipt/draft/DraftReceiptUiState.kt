package com.centsort.app.ui.receipt.draft

import com.centsort.app.domain.model.Category
import com.centsort.app.domain.model.LineItemDraft
import com.centsort.app.data.local.model.RecurringFrequency

sealed interface DraftEvent {
    data object Saved : DraftEvent
    data object Cancelled : DraftEvent
}

data class DraftReceiptUiState(
    val receiptId: String = "",
    val totalInput: String = "",
    val totalKopecks: Long? = null,
    val dateEpochDay: Long = 0L,
    val categoryId: String? = null,
    val suggestedNewCategoryName: String? = null,
    val categories: List<Category> = emptyList(),
    val note: String = "",
    val sellerName: String? = null,
    val isOcrSource: Boolean = false,
    val lineItems: List<LineItemDraft> = emptyList(),
    val repeatRegularly: Boolean = false,
    val repeatFrequency: RecurringFrequency = RecurringFrequency.MONTHLY,
    val canSave: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null
)
