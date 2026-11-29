package com.centsort.app.data.repository.mapper

import com.centsort.app.data.local.entity.CategoryEntity
import com.centsort.app.domain.model.Category

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    type = type,
    icon = icon,
    color = color,
    sortOrder = sortOrder,
    isArchived = isArchived,
    isSystem = isSystem
)

fun Category.toEntity(createdAt: Long = System.currentTimeMillis()): CategoryEntity =
    CategoryEntity(
        id = id,
        name = name,
        type = type,
        icon = icon,
        color = color,
        sortOrder = sortOrder,
        isArchived = isArchived,
        isSystem = isSystem,
        createdAt = createdAt,
        updatedAt = System.currentTimeMillis()
    )
