package com.centsort.app.data.repository

import androidx.room.withTransaction
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.entity.LineItemEntity
import com.centsort.app.data.local.entity.ReceiptEntity
import com.centsort.app.data.local.entity.TransactionEntity
import com.centsort.app.data.local.model.ReceiptSource
import com.centsort.app.data.local.model.ReceiptStatus
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.LineItemDraft
import com.centsort.app.ui.scanner.parser.ParsedOcrReceipt
import com.centsort.app.ui.scanner.parser.ParsedReceipt
import com.centsort.app.widget.WidgetUpdateBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReceiptRepository @Inject constructor(
    private val database: CentsortDatabase,
    private val budgetAlertService: BudgetAlertService
) {
    suspend fun createDraft(
        parsed: ParsedReceipt,
        sellerName: String? = null,
        lineItems: List<LineItemDraft> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            database.receiptDao().insert(
                ReceiptEntity(
                    id = id,
                    source = ReceiptSource.QR_FNS,
                    fn = parsed.fn,
                    fd = parsed.fd,
                    fp = parsed.fp,
                    sellerName = sellerName,
                    sellerInn = null,
                    totalKopecks = parsed.totalKopecks,
                    purchaseAt = parsed.purchaseAtMillis,
                    rawJson = parsed.rawQr,
                    status = ReceiptStatus.DRAFT,
                    createdAt = now,
                    updatedAt = now
                )
            )
            if (lineItems.isNotEmpty()) {
                database.lineItemDao().insertAll(
                    lineItems.mapIndexed { index, item ->
                        LineItemEntity(
                            id = item.id,
                            receiptId = id,
                            name = item.name,
                            quantityX1000 = item.quantityX1000,
                            priceKopecks = item.priceKopecks,
                            totalKopecks = item.totalKopecks,
                            categoryId = null,
                            sortOrder = index
                        )
                    }
                )
            }
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createOcrDraft(
        parsed: ParsedOcrReceipt,
        lineItems: List<LineItemDraft>
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            database.receiptDao().insert(
                ReceiptEntity(
                    id = id,
                    source = ReceiptSource.OCR,
                    fn = null,
                    fd = null,
                    fp = null,
                    sellerName = parsed.sellerName,
                    sellerInn = null,
                    totalKopecks = parsed.totalKopecks,
                    purchaseAt = parsed.purchaseAtMillis,
                    rawJson = parsed.rawText,
                    status = ReceiptStatus.DRAFT,
                    createdAt = now,
                    updatedAt = now
                )
            )
            if (lineItems.isNotEmpty()) {
                database.lineItemDao().insertAll(
                    lineItems.mapIndexed { index, item ->
                        LineItemEntity(
                            id = item.id,
                            receiptId = id,
                            name = item.name,
                            quantityX1000 = item.quantityX1000,
                            priceKopecks = item.priceKopecks,
                            totalKopecks = item.totalKopecks,
                            categoryId = null,
                            sortOrder = index
                        )
                    }
                )
            }
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDraft(id: String): ReceiptEntity? =
        database.receiptDao().getById(id)?.takeIf { it.status == ReceiptStatus.DRAFT }

    suspend fun findByFnFdFp(fn: String?, fd: String?, fp: String?): ReceiptEntity? =
        database.receiptDao().findByFdFp(fn, fd, fp)

    /** Жёсткое удаление чека: line_items удаляются по CASCADE, transactions.receiptId → SET NULL. */
    suspend fun deleteById(receiptId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            database.withTransaction {
                database.receiptDao().deleteById(receiptId)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getLineItems(receiptId: String): List<LineItemEntity> =
        database.lineItemDao().observeByReceipt(receiptId).first()

    /** Чек с позициями для экрана деталей (null, если чек не найден). */
    suspend fun getReceiptWithItems(receiptId: String): Pair<ReceiptEntity, List<LineItemEntity>>? =
        database.receiptDao().getById(receiptId)?.let { receipt ->
            receipt to database.lineItemDao().observeByReceipt(receiptId).first()
        }

    suspend fun saveAsTransaction(
        receiptId: String,
        categoryId: String,
        amountKopecks: Long,
        dateEpochDay: Long,
        note: String?,
        lineItems: List<LineItemDraft> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            database.withTransaction {
                val receipt = database.receiptDao().getById(receiptId)
                    ?: return@withTransaction Result.failure<String>(
                        NoSuchElementException("receipt not found")
                    )
                if (receipt.status != ReceiptStatus.DRAFT) {
                    return@withTransaction Result.failure(
                        IllegalStateException("receipt not draft")
                    )
                }
                val now = System.currentTimeMillis()
                database.receiptDao().update(
                    receipt.copy(
                        status = ReceiptStatus.SAVED,
                        totalKopecks = amountKopecks,
                        updatedAt = now
                    )
                )
                database.lineItemDao().deleteByReceipt(receiptId)
                if (lineItems.isNotEmpty()) {
                    database.lineItemDao().insertAll(
                        lineItems.mapIndexed { index, item ->
                            LineItemEntity(
                                id = item.id,
                                receiptId = receiptId,
                                name = item.name,
                                quantityX1000 = item.quantityX1000,
                                priceKopecks = item.priceKopecks,
                                totalKopecks = item.totalKopecks,
                                categoryId = categoryId,
                                sortOrder = index
                            )
                        }
                    )
                }
                val transactionId = UUID.randomUUID().toString()
                database.transactionDao().insert(
                    TransactionEntity(
                        id = transactionId,
                        type = TransactionType.EXPENSE,
                        amountKopecks = amountKopecks,
                        categoryId = categoryId,
                        dateEpochDay = dateEpochDay,
                        note = note,
                        source = if (receipt.source == ReceiptSource.OCR) {
                            TransactionSource.OCR_RECEIPT
                        } else {
                            TransactionSource.QR_RECEIPT
                        },
                        receiptId = receiptId,
                        accountId = CentsortDatabase.DEFAULT_ACCOUNT_ID,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                runCatching {
                    budgetAlertService.onExpense(dateEpochDay, categoryId, amountKopecks)
                }
                WidgetUpdateBus.request()
                Result.success(transactionId)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Отмена черновика: полное удаление записи, чтобы QR можно было отсканировать заново. */
    suspend fun discard(receiptId: String): Result<Unit> = deleteById(receiptId)

    suspend fun suggestCategoryForFn(fn: String?): String? {
        if (fn == null) return null
        return database.receiptDao().findLastCategoryIdByFn(fn)
    }
}
