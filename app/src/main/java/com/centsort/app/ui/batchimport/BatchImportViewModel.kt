package com.centsort.app.ui.batchimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.bankimport.BatchImportStore
import com.centsort.app.data.bankimport.MerchantNormalizer
import com.centsort.app.data.datastore.MerchantAliasStore
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.receipt.ReceiptCategoryClassifier
import com.centsort.app.data.repository.AccountRepository
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.TransactionRepository
import com.centsort.app.domain.model.Category
import com.centsort.app.ui.categories.components.pickUnusedCategoryColor
import com.centsort.app.domain.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class BatchImportViewModel @Inject constructor(
    private val batchImportStore: BatchImportStore,
    private val merchantAliasStore: MerchantAliasStore,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BatchImportUiState())
    val uiState: StateFlow<BatchImportUiState> = _uiState

    init {
        load()
    }

    private fun load() {
        val operations = batchImportStore.operations.orEmpty()
        if (operations.isEmpty()) {
            _uiState.update { it.copy(isLoading = false, error = "empty") }
            return
        }
        viewModelScope.launch {
            val accounts = accountRepository.observeActive().first()
            val defaultId = accounts.firstOrNull { it.isSystem }?.id
                ?: accounts.firstOrNull()?.id
                ?: ""
            val expenseCats = categoryRepository
                .observeByType(CategoryType.EXPENSE).first().filter { !it.isArchived }
            val incomeCats = categoryRepository
                .observeByType(CategoryType.INCOME).first().filter { !it.isArchived }
            val catsByType = mapOf(
                CategoryType.EXPENSE to expenseCats,
                CategoryType.INCOME to incomeCats
            )

            val aliases = merchantAliasStore.all()
            val items = operations.map { op ->
                val isDup = transactionRepository.isPossibleDuplicate(
                    op.dateEpochDay, op.amountKopecks, op.type, op.merchant
                )
                // Память алиасов: сырой OCR-мерчант → имя + категория
                val sig = MerchantNormalizer.signature(op.merchant)
                val alias = aliases[sig]
                val displayName = alias?.name
                    ?: MerchantNormalizer.normalize(op.merchant)
                    ?: op.merchant
                val suggestion = suggestFor(op, catsByType)
                val aliasCategory = alias?.categoryId
                    ?.takeIf { id -> catsByType.values.flatten().any { it.id == id } }
                BatchItem(
                    operation = op,
                    selected = !isDup,
                    categoryId = aliasCategory ?: suggestion.categoryId,
                    suggestedNewCategoryName = if (aliasCategory != null) null else suggestion.newName,
                    isDuplicate = isDup,
                    merchantName = displayName
                )
            }
            _uiState.update {
                it.copy(
                    items = items,
                    accounts = accounts,
                    selectedAccountId = defaultId,
                    categoriesByType = catsByType,
                    isLoading = false
                )
            }
        }
    }

    /** Приоритет: история по магазину → банковская категория/ключевые слова → предложение новой. */
    private suspend fun suggestFor(
        op: com.centsort.app.data.bankimport.BankOperation,
        catsByType: Map<CategoryType, List<Category>>
    ): Suggestion {
        val type = if (op.type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        val cats = catsByType[type].orEmpty()
        // 1. История: та же заметка (магазин) → самая частая категория
        op.merchant?.let { m ->
            transactionRepository.findTopCategoryIdByNote(m)
                ?.takeIf { id -> cats.any { it.id == id } }
                ?.let { return Suggestion(categoryId = it, newName = null) }
        }
        // 2. Банковская категория + название магазина (raw, затем свёртка OCR-омоглифов)
        val text = listOfNotNull(op.merchant, op.bankCategory).joinToString(" ")
        ReceiptCategoryClassifier.classifyByKeywords(text, cats)
            ?: ReceiptCategoryClassifier.classifyByKeywords(
                ReceiptCategoryClassifier.foldOcrLookalikes(text), cats
            )
            ?.let { return Suggestion(categoryId = it, newName = null) }
        // 3. Предложение создать категорию по банковской подписи
        val newName = op.bankCategory
            ?.trim()
            ?.replaceFirstChar { it.uppercase() }
            ?.takeIf { it.length >= 2 }
        return Suggestion(categoryId = null, newName = newName)
    }

    private data class Suggestion(val categoryId: String?, val newName: String?)

    fun onToggle(index: Int) {
        _uiState.update { s ->
            s.copy(items = s.items.mapIndexed { i, item ->
                if (i == index) item.copy(selected = !item.selected) else item
            })
        }
    }

    fun onSelectAll(select: Boolean) {
        _uiState.update { s ->
            s.copy(items = s.items.map { it.copy(selected = select) })
        }
    }

    fun onAccountChange(accountId: String) {
        _uiState.update { it.copy(selectedAccountId = accountId) }
    }

    /** Правка имени контрагента: обновляет строку и запоминает алиас. */
    fun onMerchantChange(index: Int, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val item = _uiState.value.items.getOrNull(index) ?: return
        _uiState.update { s ->
            s.copy(items = s.items.mapIndexed { i, it ->
                if (i == index) it.copy(merchantName = trimmed) else it
            })
        }
        rememberAlias(item, trimmed, item.categoryId)
    }

    private fun rememberAlias(item: BatchItem, name: String, categoryId: String?) {
        val sig = MerchantNormalizer.signature(item.operation.merchant)
        if (sig.isEmpty()) return
        viewModelScope.launch {
            merchantAliasStore.put(sig, name, categoryId)
        }
    }

    fun onCategoryChange(index: Int, categoryId: String) {
        _uiState.update { s ->
            s.copy(items = s.items.mapIndexed { i, item ->
                if (i == index) item.copy(categoryId = categoryId, suggestedNewCategoryName = null)
                else item
            })
        }
        // Запоминаем выбор категории для этого контрагента
        _uiState.value.items.getOrNull(index)?.let { item ->
            item.displayMerchant?.let { rememberAlias(item, it, categoryId) }
        }
    }

    /** Создаёт категорию (тип по операции) и назначает её строке. */
    fun createCategoryForItem(index: Int) {
        val item = _uiState.value.items.getOrNull(index) ?: return
        val name = item.suggestedNewCategoryName ?: return
        createNamedCategoryForItem(index, name)
    }

    /** Создаёт категорию с произвольным именем (диалог «+») и назначает её строке. */
    fun createNamedCategoryForItem(index: Int, name: String) {
        val state = _uiState.value
        val item = state.items.getOrNull(index) ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val type = if (item.operation.type == TransactionType.EXPENSE) {
            CategoryType.EXPENSE
        } else {
            CategoryType.INCOME
        }
        val usedColors = state.categoriesByType[type].orEmpty().map { it.color }
        viewModelScope.launch {
            categoryRepository.create(
                name = trimmed,
                type = type,
                icon = "label",
                color = pickUnusedCategoryColor(usedColors)
            ).onSuccess { category ->
                _uiState.update { s ->
                    val newCats = s.categoriesByType.toMutableMap()
                    newCats[type] = (newCats[type].orEmpty() + category)
                    s.copy(
                        categoriesByType = newCats,
                        items = s.items.mapIndexed { i, it ->
                            if (i == index) {
                                it.copy(
                                    categoryId = category.id,
                                    suggestedNewCategoryName = null
                                )
                            } else it
                        }
                    )
                }
                item.displayMerchant?.let { rememberAlias(item, it, category.id) }
            }.onFailure {
                _uiState.update { it.copy(error = "category_create_failed") }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        val accountId = state.selectedAccountId.ifBlank { return }
        val now = System.currentTimeMillis()
        val transactions = state.items
            .filter { it.selected && it.categoryId != null }
            .map { item ->
                Transaction(
                    id = UUID.randomUUID().toString(),
                    type = item.operation.type,
                    amountKopecks = item.operation.amountKopecks,
                    categoryId = item.categoryId!!,
                    categoryName = "",
                    categoryColor = 0L,
                    categoryIcon = "",
                    dateEpochDay = item.operation.dateEpochDay,
                    note = item.displayMerchant,
                    source = TransactionSource.IMPORT,
                    receiptId = null,
                    accountId = accountId,
                    createdAt = now,
                    updatedAt = now
                )
            }
        if (transactions.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            transactionRepository.insertBatch(transactions)
            batchImportStore.operations = null
            _uiState.update { it.copy(isSaving = false, savedCount = transactions.size) }
        }
    }

    fun onErrorDismissed() {
        _uiState.update { it.copy(error = null) }
    }
}
