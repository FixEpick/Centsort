package com.centsort.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "line_items",
    indices = [
        Index(value = ["receiptId"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receiptId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class LineItemEntity(
    @PrimaryKey
    val id: String,
    val receiptId: String,
    val name: String,
    val quantityX1000: Long,
    val priceKopecks: Long,
    val totalKopecks: Long,
    val categoryId: String?,
    val sortOrder: Int
)
