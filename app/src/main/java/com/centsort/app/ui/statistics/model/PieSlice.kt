package com.centsort.app.ui.statistics.model

data class PieSlice(
    val categoryId: String,
    val label: String,
    val colorLong: Long,
    val amountKopecks: Long,
    val fraction: Float
)
