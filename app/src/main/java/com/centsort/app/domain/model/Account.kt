package com.centsort.app.domain.model

data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val initialBalanceKopecks: Long,
    val color: Long,
    val icon: String,
    val sortOrder: Int,
    val isArchived: Boolean,
    val isSystem: Boolean,
    val isShared: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val currentBalanceKopecks: Long = initialBalanceKopecks
)
