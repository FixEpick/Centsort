package com.centsort.app.domain.model

data class Transfer(
    val id: String,
    val fromAccountId: String,
    val toAccountId: String,
    val fromAccountName: String,
    val toAccountName: String,
    val amountKopecks: Long,
    val dateEpochDay: Long,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long
)
