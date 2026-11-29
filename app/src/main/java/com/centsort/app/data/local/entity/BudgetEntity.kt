package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["categoryId", "year", "month"], unique = true),
        Index(value = ["year", "month"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class BudgetEntity(
    @PrimaryKey
    val id: String,
    val categoryId: String,
    val year: Int,
    val month: Int,
    val limitKopecks: Long,
    @ColumnInfo(defaultValue = "1")
    val notifyOnExceed: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)
