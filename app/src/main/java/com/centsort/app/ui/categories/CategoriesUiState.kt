package com.centsort.app.ui.categories

import androidx.annotation.StringRes
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.domain.model.Category

data class CategoriesUiState(
    val type: CategoryType = CategoryType.EXPENSE,
    val showArchived: Boolean = false,
    val categories: List<Category> = emptyList(),
    val dialog: CategoryDialog? = null,
    @StringRes val errorRes: Int? = null
)

sealed interface CategoryDialog {
    data object Create : CategoryDialog
    data class Edit(val category: Category) : CategoryDialog
}
