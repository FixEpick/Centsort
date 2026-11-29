package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.centsort.app.data.local.model.CategoryType

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["type", "isArchived", "sortOrder"]),
        Index(value = ["name", "type"], unique = true)
    ]
)
data class CategoryEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    val type: CategoryType,
    val icon: String,
    val color: Long,
    @ColumnInfo(defaultValue = "0")
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isSystem: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
