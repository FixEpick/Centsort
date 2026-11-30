package com.centsort.app.ui.batchimport

import com.centsort.app.data.bankimport.BankOperation
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Category

/** Одна строка пакетного импорта: распознанная операция + UI-состояние. */
data class BatchItem(
    val operation: BankOperation,
    val selected: Boolean,
    val categoryId: String?,
    val suggestedNewCategoryName: String?,
    val isDuplicate: Boolean,
    /** Отображаемое/отредактированное имя контрагента (null → operation.merchant). */
    val merchantName: String? = null
) {
    /** Подпись для заметки транзакции: правка пользователя или нормализованное имя. */
    val displayMerchant: String?
        get() = merchantName ?: operation.merchant
}

data class BatchImportUiState(
    val items: List<BatchItem> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: String = "",
    val categoriesByType: Map<CategoryType, List<Category>> = emptyMap(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val savedCount: Int = 0,
    val error: String? = null
) {
    val selectedCount: Int get() = items.count { it.selected && it.categoryId != null }
}
