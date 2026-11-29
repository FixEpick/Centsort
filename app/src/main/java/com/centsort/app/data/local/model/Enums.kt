package com.centsort.app.data.local.model

enum class CategoryType { INCOME, EXPENSE }

enum class TransactionType { INCOME, EXPENSE }

enum class TransactionSource { MANUAL, QR_RECEIPT, OCR_RECEIPT, IMPORT }

enum class ReceiptSource { QR_FNS, OCR, MANUAL }

enum class ReceiptStatus { DRAFT, SAVED, DISCARDED }
