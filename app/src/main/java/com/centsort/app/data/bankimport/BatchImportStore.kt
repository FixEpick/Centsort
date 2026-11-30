package com.centsort.app.data.bankimport

import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory передача распознанных операций между ScannerViewModel
 * и экраном пакетного импорта (навигация без сериализации списка).
 */
@Singleton
class BatchImportStore @Inject constructor() {
    var operations: List<BankOperation>? = null
}
