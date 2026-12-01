package com.centsort.app.domain.model

import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType

data class Transaction(
    val id: String,
    val type: TransactionType,
    val amountKopecks: Long,
    val categoryId: String,
    val categoryName: String,
    val categoryColor: Long,
    val categoryIcon: String,
    val dateEpochDay: Long,
    val note: String?,
    val source: TransactionSource,
    val receiptId: String?,
    val accountId: String,
    val authorName: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)
