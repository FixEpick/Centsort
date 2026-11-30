package com.centsort.app.domain.model

import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType

data class RecurringPayment(
    val id: String,
    val title: String,
    val type: TransactionType,
    val amountKopecks: Long,
    val accountId: String,
    val accountName: String,
    val categoryId: String,
    val categoryName: String,
    val categoryColor: Long = 0L,
    val categoryIcon: String = "",
    val note: String?,
    val frequency: RecurringFrequency,
    val dayOfMonth: Int?,
    val nextRunEpochDay: Long,
    val autoCreate: Boolean,
    val isActive: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)
