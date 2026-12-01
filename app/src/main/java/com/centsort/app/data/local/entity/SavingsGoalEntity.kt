package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "savings_goals",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["account_id"])]
)
data class SavingsGoalEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val targetKopecks: Long,
    val savedKopecks: Long,
    val targetEpochDay: Long?,
    @ColumnInfo(name = "account_id")
    val accountId: String?,
    val icon: String,
    val color: Long,
    val createdAt: Long,
    val updatedAt: Long
)
