package com.centsort.app.ui.budgets

import com.centsort.app.domain.model.Category
import java.time.YearMonth

data class BudgetsUiState(
    val yearMonth: YearMonth = YearMonth.now(),
    val rows: List<BudgetRowUi> = emptyList(),
    val dialog: BudgetRowUi? = null
)

data class BudgetRowUi(
    val category: Category,
    val budgetId: String?,
    val limitKopecks: Long?,
    val spentKopecks: Long,
    val notifyOnExceed: Boolean
) {
    val ratio: Float?
        get() = limitKopecks?.takeIf { it > 0 }
            ?.let { (spentKopecks.toDouble() / it).toFloat().coerceIn(0f, 1.5f) }
}
