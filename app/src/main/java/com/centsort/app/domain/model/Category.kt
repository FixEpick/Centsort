package com.centsort.app.domain.model

import com.centsort.app.data.local.model.CategoryType

data class Category(
    val id: String,
    val name: String,
    val type: CategoryType,
    val icon: String,
    val color: Long,
    val sortOrder: Int,
    val isArchived: Boolean,
    val isSystem: Boolean
)
