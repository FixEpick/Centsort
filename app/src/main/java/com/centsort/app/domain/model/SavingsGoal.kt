package com.centsort.app.domain.model

/** Финансовая цель (копилка). Прогресс — savedKopecks или баланс привязанного счёта. */
data class SavingsGoal(
    val id: String,
    val name: String,
    val targetKopecks: Long,
    val savedKopecks: Long,
    val targetEpochDay: Long?,
    val accountId: String?,
    val accountName: String?,
    val icon: String,
    val color: Long,
    val createdAt: Long,
    val updatedAt: Long,
    /** Текущий прогресс: баланс счёта, если привязан, иначе savedKopecks. */
    val progressKopecks: Long = savedKopecks
) {
    val progressFraction: Float
        get() = if (targetKopecks > 0) (progressKopecks.toFloat() / targetKopecks).coerceIn(0f, 1f) else 0f

    val isCompleted: Boolean get() = progressKopecks >= targetKopecks && targetKopecks > 0
}
