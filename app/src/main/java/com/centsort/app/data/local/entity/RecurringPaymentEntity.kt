package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType

@Entity(
    tableName = "recurring_payments",
    indices = [
        Index(value = ["is_active", "next_run_epoch_day"]),
        Index(value = ["account_id"]),
        Index(value = ["category_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class RecurringPaymentEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val type: TransactionType,
    @ColumnInfo(name = "amount_kopecks")
    val amountKopecks: Long,
    @ColumnInfo(name = "account_id")
    val accountId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    val note: String?,
    val frequency: RecurringFrequency,
    @ColumnInfo(name = "day_of_month")
    val dayOfMonth: Int?,
    @ColumnInfo(name = "next_run_epoch_day")
    val nextRunEpochDay: Long,
    @ColumnInfo(name = "auto_create")
    val autoCreate: Boolean,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
