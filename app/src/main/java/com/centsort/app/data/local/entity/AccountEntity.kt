package com.centsort.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.centsort.app.domain.model.AccountType

@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["is_archived", "sort_order"])
    ]
)
data class AccountEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val type: AccountType,
    @ColumnInfo(name = "initial_balance_kopecks")
    val initialBalanceKopecks: Long,
    val color: Long,
    val icon: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false,
    @ColumnInfo(name = "is_system")
    val isSystem: Boolean = false,
    @ColumnInfo(name = "is_shared")
    val isShared: Boolean = true,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
