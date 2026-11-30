package com.centsort.app.ui.receipt.draft

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.RecurringPaymentEntity
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.ReceiptSource
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.data.recurring.RecurringScheduler
import com.centsort.app.data.repository.RecurringPaymentRepository
import com.centsort.app.data.local.model.ReceiptStatus
import com.centsort.app.data.receipt.ReceiptCategoryClassifier
import com.centsort.app.ui.categories.components.pickUnusedCategoryColor
import com.centsort.app.ui.scanner.parser.ReceiptOcrParser
import com.centsort.app.data.repository.CategoryRepository
import com.centsort.app.data.repository.ReceiptRepository
import com.centsort.app.domain.model.LineItemDraft
import com.centsort.app.util.parseToKopecksOrNull
import com.centsort.app.util.todayEpochDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.text.NumberFormat
import javax.inject.Inject

@HiltViewModel
class DraftReceiptViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val receiptRepository: ReceiptRepository,
    private val categoryRepository: CategoryRepository,
    private val categoryClassifier: ReceiptCategoryClassifier,
    private val recurringPaymentRepository: RecurringPaymentRepository
) : ViewModel() {

    private val receiptId: String = checkNotNull(savedStateHandle["receiptId"])

    private val _uiState = MutableStateFlow(DraftReceiptUiState(receiptId = receiptId))
    val uiState: StateFlow<DraftReceiptUiState> = _uiState

    private val _events = Channel<DraftEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val receipt = receiptRepository.getDraft(receiptId)
            if (receipt == null) {
                _uiState.update { it.copy(isLoading = false, error = "load_failed") }
                return@launch
            }
            val categories = categoryRepository
                .observeByType(CategoryType.EXPENSE)
                .first()
                .filter { !it.isArchived }

            val totalKopecks = receipt.totalKopecks
            val totalInput = totalKopecks?.let { kopecks ->
                val fmt = NumberFormat.getNumberInstance()
                fmt.minimumFractionDigits = 2
                fmt.maximumFractionDigits = 2
                fmt.format(BigDecimal.valueOf(kopecks).movePointLeft(2))
            } ?: ""

            val dateEpochDay = receipt.purchaseAt
                ?.let {
                    java.time.Instant.ofEpochMilli(it)
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate()
                        .toEpochDay()
                }
                ?: todayEpochDay()

            val lineItems = receiptRepository.getLineItems(receiptId).map { entity ->
                LineItemDraft(
                    id = entity.id,
                    name = entity.name,
                    quantityX1000 = entity.quantityX1000,
                    priceKopecks = entity.priceKopecks,
                    totalKopecks = entity.totalKopecks,
                    sortOrder = entity.sortOrder
                )
            }

            // Заметка из поля «Сообщение/Комментарий/Назначение» квитанции
            val extractedNote = receipt.rawJson
                ?.let { ReceiptOcrParser.extractNote(it) }
                ?.takeIf { it.isNotBlank() }

            var suggested = receiptRepository.suggestCategoryForFn(receipt.fn)
                ?.takeIf { id -> categories.any { it.id == id } }
                ?: run {
                    val inn = receipt.sellerName
                        ?.let { Regex("ИНН\\s*(\\d{10}|\\d{12})").find(it)?.groupValues?.get(1) }
                    categoryClassifier.suggestCategory(
                        sellerName = receipt.sellerName,
                        sellerInn = inn,
                        lineItemNames = lineItems.map { it.name },
                        categories = categories
                    )
                }

            // Автоподбор категории по заметке платежа (СБП/переводы)
            var suggestedNewCategory: String? = null
            if (suggested == null && extractedNote != null) {
                val match = ReceiptCategoryClassifier.matchNoteCategory(
                    extractedNote, categories
                )
                if (match?.categoryId != null) {
                    suggested = match.categoryId
                } else {
                    suggestedNewCategory = match?.newCategoryName
                }
            }

            _uiState.update {
                it.copy(
                    totalInput = totalInput,
                    totalKopecks = totalKopecks,
                    dateEpochDay = dateEpochDay,
                    categories = categories,
                    categoryId = suggested,
                    suggestedNewCategoryName = suggestedNewCategory,
                    note = extractedNote ?: it.note,
                    sellerName = receipt.sellerName,
                    isOcrSource = receipt.source == ReceiptSource.OCR,
                    lineItems = lineItems,
                    canSave = totalKopecks != null && totalKopecks > 0 && suggested != null,
                    isLoading = false
                )
            }
        }
    }

    fun onTotalChange(input: String) {
        val kopecks = parseToKopecksOrNull(input)
        _uiState.update {
            it.copy(
                totalInput = input,
                totalKopecks = kopecks,
                canSave = kopecks != null && kopecks > 0 && it.categoryId != null
            )
        }
    }

    fun onDateChange(epochDay: Long) {
        _uiState.update { it.copy(dateEpochDay = epochDay) }
    }

    fun onCategoryChange(id: String) {
        _uiState.update {
            it.copy(
                categoryId = id,
                canSave = it.totalKopecks != null && it.totalKopecks > 0
            )
        }
    }

    fun onNoteChange(note: String) {
        _uiState.update { it.copy(note = note) }
    }

    fun onRepeatToggle(enabled: Boolean) {
        _uiState.update { it.copy(repeatRegularly = enabled) }
    }

    fun onRepeatFrequencyChange(frequency: RecurringFrequency) {
        _uiState.update { it.copy(repeatFrequency = frequency) }
    }

    /** Создаёт категорию расхода по предложенному имени и выбирает её для чека. */
    fun createSuggestedCategory() {
        val name = _uiState.value.suggestedNewCategoryName ?: return
        createCategory(name)
    }

    /** Создаёт категорию с произвольным именем (диалог «+») и выбирает её для чека. */
    fun createCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val usedColors = _uiState.value.categories.map { it.color }
            categoryRepository.create(
                name = trimmed,
                type = CategoryType.EXPENSE,
                icon = "shopping_cart",
                color = pickUnusedCategoryColor(usedColors)
            ).onSuccess { category ->
                _uiState.update {
                    it.copy(
                        categories = it.categories + category,
                        categoryId = category.id,
                        suggestedNewCategoryName = null,
                        canSave = it.totalKopecks != null && it.totalKopecks > 0
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(error = "category_create_failed") }
            }
        }
    }

    // ── Позиции чека ────────────────────────────────────────────────

    fun onAddLineItem(item: LineItemDraft) {
        _uiState.update {
            it.copy(lineItems = it.lineItems + item.copy(sortOrder = it.lineItems.size))
        }
    }

    fun onUpdateLineItem(item: LineItemDraft) {
        _uiState.update {
            it.copy(lineItems = it.lineItems.map { existing ->
                if (existing.id == item.id) item else existing
            })
        }
    }

    fun onDeleteLineItem(id: String) {
        _uiState.update {
            it.copy(lineItems = it.lineItems.filterNot { item -> item.id == id })
        }
    }

    fun save() {
        val state = _uiState.value
        val total = state.totalKopecks ?: return
        val cat = state.categoryId ?: return
        viewModelScope.launch {
            receiptRepository.saveAsTransaction(
                receiptId = state.receiptId,
                categoryId = cat,
                amountKopecks = total,
                dateEpochDay = state.dateEpochDay,
                note = state.note.ifBlank { null },
                lineItems = state.lineItems
            ).onSuccess {
                if (state.repeatRegularly) {
                    createRecurringFromDraft(state, cat, total)
                }
                _events.send(DraftEvent.Saved)
            }.onFailure {
                _uiState.update { it.copy(error = "save_failed") }
            }
        }
    }

    /** Создаёт регулярный платёж из сохранённого чека (подписка/аренда и т.п.). */
    private suspend fun createRecurringFromDraft(
        state: DraftReceiptUiState,
        categoryId: String,
        amountKopecks: Long
    ) {
        val frequency = state.repeatFrequency
        val dayOfMonth = java.time.LocalDate.ofEpochDay(state.dateEpochDay).dayOfMonth
        val nextRun = RecurringScheduler.advance(
            state.dateEpochDay, frequency, dayOfMonth
        )
        val title = state.note.ifBlank { state.sellerName.orEmpty() }
            .ifBlank {
                state.categories.firstOrNull { it.id == categoryId }?.name.orEmpty()
            }
        if (title.isBlank()) return
        val now = System.currentTimeMillis()
        recurringPaymentRepository.save(
            RecurringPaymentEntity(
                id = java.util.UUID.randomUUID().toString(),
                title = title,
                type = TransactionType.EXPENSE,
                amountKopecks = amountKopecks,
                accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                categoryId = categoryId,
                note = state.note.ifBlank { null },
                frequency = frequency,
                dayOfMonth = dayOfMonth,
                nextRunEpochDay = nextRun,
                autoCreate = true,
                isActive = true,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun discard() {
        viewModelScope.launch {
            receiptRepository.discard(receiptId)
            _events.send(DraftEvent.Cancelled)
        }
    }

    fun onErrorDismissed() {
        _uiState.update { it.copy(error = null) }
    }
}
