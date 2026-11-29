package com.centsort.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.centsort.app.data.local.model.ReceiptSource
import com.centsort.app.data.local.model.ReceiptStatus

@Entity(
    tableName = "receipts",
    indices = [
        Index(value = ["fn", "fd", "fp"], unique = true),
        Index(value = ["status"])
    ]
)
data class ReceiptEntity(
    @PrimaryKey
    val id: String,
    val source: ReceiptSource,
    val fn: String?,
    val fd: String?,
    val fp: String?,
    val sellerName: String?,
    val sellerInn: String?,
    val totalKopecks: Long?,
    val purchaseAt: Long?,
    val rawJson: String?,
    val status: ReceiptStatus,
    val createdAt: Long,
    val updatedAt: Long
)
