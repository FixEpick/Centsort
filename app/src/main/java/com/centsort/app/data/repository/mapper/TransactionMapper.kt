package com.centsort.app.data.repository.mapper

import com.centsort.app.data.local.dao.TransactionWithCategory
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.domain.model.Transaction

fun TransactionWithCategory.toDomain(): Transaction = Transaction(
    id = id,
    type = type,
    amountKopecks = amountKopecks,
    categoryId = categoryId,
    categoryName = categoryName,
    categoryColor = categoryColor,
    categoryIcon = categoryIcon,
    dateEpochDay = dateEpochDay,
    note = note,
    source = source,
    receiptId = receiptId,
    accountId = accountId,
    authorName = authorName,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    type = type,
    amountKopecks = amountKopecks,
    categoryId = categoryId,
    dateEpochDay = dateEpochDay,
    note = note,
    source = source,
    receiptId = receiptId,
    accountId = accountId,
    authorName = authorName,
    createdAt = createdAt,
    updatedAt = updatedAt
)
