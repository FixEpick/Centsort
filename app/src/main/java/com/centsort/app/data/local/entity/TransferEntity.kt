package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["from_account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["to_account_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["date_epoch_day"]),
        Index(value = ["from_account_id"]),
        Index(value = ["to_account_id"])
    ]
)
data class TransferEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "from_account_id")
    val fromAccountId: String,
    @ColumnInfo(name = "to_account_id")
    val toAccountId: String,
    @ColumnInfo(name = "amount_kopecks")
    val amountKopecks: Long,
    @ColumnInfo(name = "date_epoch_day")
    val dateEpochDay: Long,
    val note: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
