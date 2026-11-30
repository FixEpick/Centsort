package com.centsort.app.ui.recurring

import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.Account
import com.centsort.app.domain.model.Category
import com.centsort.app.domain.model.RecurringPayment

/** Данные формы создания/редактирования регулярного платежа. */
data class RecurringPaymentInput(
    val title: String,
    val type: TransactionType,
    val amountKopecks: Long,
    val accountId: String,
    val categoryId: String,
    val note: String?,
    val frequency: RecurringFrequency,
    val dayOfMonth: Int?,
    val nextRunEpochDay: Long,
    val autoCreate: Boolean
)

data class RecurringPaymentsUiState(
    val items: List<RecurringPayment> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val categoriesByType: Map<CategoryType, List<Category>> = emptyMap(),
    val monthlyExpenseKopecks: Long = 0L,
    val isLoading: Boolean = true,
    /** id редактируемого платежа; null + showEditor=false — шит закрыт. */
    val editingId: String? = null,
    val showEditor: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null
)
