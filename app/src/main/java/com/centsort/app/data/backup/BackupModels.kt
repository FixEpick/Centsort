package com.centsort.app.data.backup

import com.centsort.app.domain.model.BackupFrequency
import com.centsort.app.data.datastore.BackupSettings

data class BackupMeta(
    val schemaVersion: Int,
    val appVersion: String,
    val exportedAt: Long,
    val counts: Map<String, Int>
)

data class TablePreview(
    val newRows: Int,
    val duplicateRows: Int,
    val errorRows: Int
)

data class ImportError(
    val file: String,
    val line: Int,
    val reason: String
)

data class ImportPreview(
    val meta: BackupMeta,
    val counts: Map<String, TablePreview>,
    val errors: List<ImportError>
)

data class ImportResult(
    val inserted: Map<String, Int>,
    val skipped: Map<String, Int>,
    val errors: List<ImportError>,
    val createdCategories: Int
)

enum class ImportMode { MERGE, REPLACE }
