package com.centsort.app.domain.model

data class BudgetProgress(
    val budget: Budget,
    val spentKopecks: Long
) {
    val ratio: Float
        get() = if (budget.limitKopecks <= 0) 0f
        else (spentKopecks.toDouble() / budget.limitKopecks).toFloat().coerceIn(0f, 1.5f)
}
