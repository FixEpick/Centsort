package com.centsort.app.data.repository.mapper

import com.centsort.app.data.local.entity.TransferEntity
import com.centsort.app.domain.model.Transfer

fun TransferEntity.toDomain(fromAccountName: String = "", toAccountName: String = ""): Transfer = Transfer(
    id = id,
    fromAccountId = fromAccountId,
    toAccountId = toAccountId,
    fromAccountName = fromAccountName,
    toAccountName = toAccountName,
    amountKopecks = amountKopecks,
    dateEpochDay = dateEpochDay,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun Transfer.toEntity(createdAtTime: Long = createdAt, updatedAtTime: Long = System.currentTimeMillis()): TransferEntity =
    TransferEntity(
        id = id,
        fromAccountId = fromAccountId,
        toAccountId = toAccountId,
        amountKopecks = amountKopecks,
        dateEpochDay = dateEpochDay,
        note = note,
        createdAt = if (createdAtTime == 0L) System.currentTimeMillis() else createdAtTime,
        updatedAt = updatedAtTime
    )
