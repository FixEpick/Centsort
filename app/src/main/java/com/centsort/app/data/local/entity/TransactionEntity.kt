package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dateEpochDay"]),
        Index(value = ["categoryId"]),
        Index(value = ["type", "dateEpochDay"]),
        Index(value = ["account_id"]),
        Index(value = ["account_id", "dateEpochDay"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receiptId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class TransactionEntity(
    @PrimaryKey
    val id: String,
    val type: TransactionType,
    val amountKopecks: Long,
    val categoryId: String,
    val dateEpochDay: Long,
    val note: String?,
    val source: TransactionSource,
    val receiptId: String?,
    @ColumnInfo(name = "account_id")
    val accountId: String,
    @ColumnInfo(name = "author_name")
    val authorName: String? = null,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
