package com.centsort.app.data.repository.mapper

import com.centsort.app.data.local.entity.AccountEntity
import com.centsort.app.domain.model.Account

fun AccountEntity.toDomain(currentBalanceKopecks: Long = initialBalanceKopecks): Account = Account(
    id = id,
    name = name,
    type = type,
    initialBalanceKopecks = initialBalanceKopecks,
    color = color,
    icon = icon,
    sortOrder = sortOrder,
    isArchived = isArchived,
    isSystem = isSystem,
    isShared = isShared,
    createdAt = createdAt,
    updatedAt = updatedAt,
    currentBalanceKopecks = currentBalanceKopecks
)

fun Account.toEntity(createdAtTime: Long = createdAt, updatedAtTime: Long = System.currentTimeMillis()): AccountEntity =
    AccountEntity(
        id = id,
        name = name,
        type = type,
        initialBalanceKopecks = initialBalanceKopecks,
        color = color,
        icon = icon,
        sortOrder = sortOrder,
        isArchived = isArchived,
        isSystem = isSystem,
        isShared = isShared,
        createdAt = if (createdAtTime == 0L) System.currentTimeMillis() else createdAtTime,
        updatedAt = updatedAtTime
    )
