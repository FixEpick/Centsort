package com.centsort.app.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.R
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.DuplicateCategoryException
import com.centsort.app.domain.model.Category
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    private val selectedType = MutableStateFlow(CategoryType.EXPENSE)
    private val showArchived = MutableStateFlow(false)
    private val dialog = MutableStateFlow<CategoryDialog?>(null)
    private val errorRes = MutableStateFlow<Int?>(null)
    private var reorderJob: Job? = null

    val uiState: StateFlow<CategoriesUiState> =
        combine(selectedType, showArchived) { type, archived -> type to archived }
            .flatMapLatest { (type, archived) ->
                categoryRepository.observeByType(type).combine(showArchived) { list, show ->
                    CategoriesUiState(
                        type = type,
                        showArchived = show,
                        categories = if (show) list else list.filter { !it.isArchived }
                    )
                }
            }
            .combine(dialog) { state, d -> state.copy(dialog = d) }
            .combine(errorRes) { state, e -> state.copy(errorRes = e) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                CategoriesUiState()
            )

    fun onTabChange(type: CategoryType) {
        selectedType.value = type
    }

    fun onToggleArchived(show: Boolean) {
        showArchived.value = show
    }

    fun onCreateClick() {
        errorRes.value = null
        dialog.value = CategoryDialog.Create
    }

    fun onEditClick(category: Category) {
        errorRes.value = null
        dialog.value = CategoryDialog.Edit(category)
    }

    fun onDialogDismiss() {
        dialog.value = null
        errorRes.value = null
    }

    fun onSave(name: String, type: CategoryType, icon: String, color: Long) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = dialog.value
            val result = when (current) {
                is CategoryDialog.Create -> categoryRepository.create(
                    name = trimmed,
                    type = type,
                    icon = icon,
                    color = color
                )
                is CategoryDialog.Edit -> {
                    val updated = current.category.copy(
                        name = trimmed,
                        icon = icon,
                        color = color
                    )
                    categoryRepository.update(updated)
                }
                null -> return@launch
            }
            result.onSuccess {
                dialog.value = null
                errorRes.value = null
            }.onFailure { e ->
                if (e is DuplicateCategoryException) {
                    errorRes.value = R.string.categories_duplicate
                } else {
                    android.util.Log.w("CategoriesVM", "save failed", e)
                }
            }
        }
    }

    fun onArchive(id: String) {
        viewModelScope.launch {
            categoryRepository.archive(id)
                .onFailure { android.util.Log.w("CategoriesVM", "archive failed", it) }
        }
    }

    fun onUnarchive(id: String) {
        viewModelScope.launch {
            categoryRepository.unarchive(id)
                .onFailure { android.util.Log.w("CategoriesVM", "unarchive failed", it) }
        }
    }

    fun onMoveUp(index: Int) = move(index, index - 1)

    fun onMoveDown(index: Int) = move(index, index + 1)

    /** Перетаскивание: переместить элемент с индекса [from] на индекс [to]. */
    fun onReorder(from: Int, to: Int) = move(from, to)

    private fun move(from: Int, to: Int) {
        val list = uiState.value.categories
        if (to < 0 || to >= list.size) return
        val reordered = list.toMutableList().apply {
            add(to, removeAt(from))
        }
        persistOrder(reordered.map { it.id })
    }

    private fun persistOrder(ids: List<String>) {
        reorderJob?.cancel()
        reorderJob = viewModelScope.launch {
            delay(200)
            categoryRepository.reorder(selectedType.value, ids)
        }
    }
}
