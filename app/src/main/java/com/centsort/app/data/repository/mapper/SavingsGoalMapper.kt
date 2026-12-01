package com.centsort.app.data.repository.mapper

import com.centsort.app.data.local.entity.SavingsGoalEntity
import com.centsort.app.domain.model.SavingsGoal

fun SavingsGoalEntity.toDomain(
    accountName: String? = null,
    progressKopecks: Long = savedKopecks
): SavingsGoal = SavingsGoal(
    id = id,
    name = name,
    targetKopecks = targetKopecks,
    savedKopecks = savedKopecks,
    targetEpochDay = targetEpochDay,
    accountId = accountId,
    accountName = accountName,
    icon = icon,
    color = color,
    createdAt = createdAt,
    updatedAt = updatedAt,
    progressKopecks = progressKopecks
)

fun SavingsGoal.toEntity(createdAtTime: Long = createdAt): SavingsGoalEntity = SavingsGoalEntity(
    id = id,
    name = name,
    targetKopecks = targetKopecks,
    savedKopecks = savedKopecks,
    targetEpochDay = targetEpochDay,
    accountId = accountId,
    icon = icon,
    color = color,
    createdAt = createdAtTime,
    updatedAt = System.currentTimeMillis()
)
