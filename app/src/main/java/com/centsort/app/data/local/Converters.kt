package com.centsort.app.data.local

import androidx.room.TypeConverter
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.local.model.ReceiptSource
import com.centsort.app.data.local.model.ReceiptStatus
import com.centsort.app.data.local.model.RecurringFrequency
import com.centsort.app.data.local.model.TransactionSource
import com.centsort.app.data.local.model.TransactionType

class Converters {
    @TypeConverter
    fun categoryTypeToString(value: CategoryType): String = value.name

    @TypeConverter
    fun stringToCategoryType(value: String): CategoryType = CategoryType.valueOf(value)

    @TypeConverter
    fun transactionTypeToString(value: TransactionType): String = value.name

    @TypeConverter
    fun stringToTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun transactionSourceToString(value: TransactionSource): String = value.name

    @TypeConverter
    fun stringToTransactionSource(value: String): TransactionSource = TransactionSource.valueOf(value)

    @TypeConverter
    fun receiptSourceToString(value: ReceiptSource): String = value.name

    @TypeConverter
    fun stringToReceiptSource(value: String): ReceiptSource = ReceiptSource.valueOf(value)

    @TypeConverter
    fun receiptStatusToString(value: ReceiptStatus): String = value.name

    @TypeConverter
    fun stringToReceiptStatus(value: String): ReceiptStatus = ReceiptStatus.valueOf(value)

    @TypeConverter
    fun recurringFrequencyToString(value: RecurringFrequency): String = value.name

    @TypeConverter
    fun stringToRecurringFrequency(value: String): RecurringFrequency = RecurringFrequency.valueOf(value)
}
