package com.centsort.app.data.repository.mapper

import com.centsort.app.data.local.dao.BudgetWithCategory
import com.centsort.app.data.local.entity.BudgetEntity
import com.centsort.app.domain.model.Budget

fun BudgetWithCategory.toDomain(): Budget = Budget(
    id = id,
    categoryId = categoryId,
    categoryName = categoryName,
    categoryColor = categoryColor,
    year = year,
    month = month,
    limitKopecks = limitKopecks,
    notifyOnExceed = notifyOnExceed
)

fun Budget.toEntity(createdAt: Long = System.currentTimeMillis()): BudgetEntity =
    BudgetEntity(
        id = id,
        categoryId = categoryId,
        year = year,
        month = month,
        limitKopecks = limitKopecks,
        notifyOnExceed = notifyOnExceed,
        createdAt = createdAt,
        updatedAt = System.currentTimeMillis()
    )
