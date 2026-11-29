package com.centsort.app.domain.model

/**
 * Черновая позиция чека для редактирования перед сохранением.
 * quantityX1000 — количество ×1000 (Long), priceKopecks/totalKopecks — копейки (Long).
 */
data class LineItemDraft(
    val id: String,
    val name: String,
    val quantityX1000: Long,
    val priceKopecks: Long,
    val totalKopecks: Long,
    val sortOrder: Int = 0
)
