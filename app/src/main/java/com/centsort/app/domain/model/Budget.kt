package com.centsort.app.domain.model

data class Budget(
    val id: String,
    val categoryId: String,
    val categoryName: String,
    val categoryColor: Long,
    val year: Int,
    val month: Int,
    val limitKopecks: Long,
    val notifyOnExceed: Boolean
)
