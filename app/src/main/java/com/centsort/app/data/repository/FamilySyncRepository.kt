package com.centsort.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.centsort.app.data.datastore.FamilySettings
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.family.FamilyCrypto
import com.centsort.app.data.family.FamilyMergeReport
import com.centsort.app.data.family.FamilyPackage
import com.centsort.app.data.family.FamilyP2pManager
import com.centsort.app.data.family.FamilySyncEngine
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.work.FamilySyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class FamilySyncMethod(val value: String) {
    FOLDER("folder"),
    P2P("p2p");

    companion object {
        fun from(value: String?): FamilySyncMethod =
            entries.firstOrNull { it.value == value } ?: FOLDER
    }
}

data class FamilySyncResult(
    val ok: Boolean,
    val message: String,
    val report: FamilyMergeReport? = null
)

/**
 * Оркестратор семейного бюджета: настройки, экспорт/импорт через общую
 * папку (SAF), ручной обмен файлом и синхронизация по локальному Wi-Fi.
 */
@Singleton
open class FamilySyncRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CentsortDatabase,
    private val dataStore: SettingsDataStore,
    private val engine: FamilySyncEngine,
    private val p2p: FamilyP2pManager
) {
    open val settings: Flow<FamilySettings> = dataStore.familySettings

    open suspend fun saveSettings(
        enabled: Boolean,
        authorName: String?,
        password: String?,
        method: FamilySyncMethod
    ) {
        dataStore.setFamilyEnabled(enabled)
        dataStore.setFamilyAuthor(authorName?.trim()?.ifEmpty { null })
        dataStore.setFamilyPassword(password?.ifEmpty { null })
        dataStore.setFamilySyncMethod(method.value)
    }

    open suspend fun setFolderUri(uri: String?) = dataStore.setFamilyFolderUri(uri)

    private suspend fun requireCredentials(): FamilySettings {
        val s = dataStore.familySettings.first()
        require(s.enabled) { "family mode disabled" }
        require(!s.authorName.isNullOrBlank()) { "author name required" }
        require(!s.password.isNullOrBlank()) { "family password required" }
        return s
    }

    /** Собирает и шифрует пакет. null — если семейный режим не настроен. */
    suspend fun buildEncryptedPackage(): ByteArray? {
        val s = dataStore.familySettings.first()
        if (!s.enabled || s.authorName.isNullOrBlank() || s.password.isNullOrBlank()) {
            return null
        }
        val plain = FamilyPackage.build(db, s.authorName)
        return FamilyCrypto.encrypt(s.password, plain)
    }

    // ── Folder sync ──────────────────────────────────────────────────

    /** Запись своего пакета в общую папку (перезапись). */
    open suspend fun exportToFolder(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val s = requireCredentials()
            val folderUri = s.folderUri ?: error("folder not selected")
            val encrypted = buildEncryptedPackage() ?: error("cannot build package")
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: error("folder unavailable")
            val fileName = packageFileName(s.authorName!!)
            tree.findFile(fileName)?.delete()
            val file = tree.createFile("application/zip", fileName)
                ?: error("cannot create file")
            context.contentResolver.openOutputStream(file.uri, "wt")?.use { out ->
                out.write(encrypted)
            } ?: error("cannot open output")
            dataStore.markFamilyFileSeen("$fileName:${file.lastModified()}")
        }
    }

    /** Чтение новых пакетов из общей папки и слияние. */
    open suspend fun importFromFolder(): Result<FamilyMergeReport> = withContext(Dispatchers.IO) {
        runCatching {
            val s = requireCredentials()
            val folderUri = s.folderUri ?: error("folder not selected")
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: error("folder unavailable")
            var merged: FamilyMergeReport? = null
            tree.listFiles()
                .filter { it.isFile && it.name?.startsWith(FamilyPackage.FILE_PREFIX) == true &&
                    it.name?.endsWith(FamilyPackage.FILE_SUFFIX) == true }
                .forEach { file ->
                    val seenKey = "${file.name}:${file.lastModified()}"
                    if (seenKey in s.seenFiles) return@forEach
                    val bytes = context.contentResolver.openInputStream(file.uri)?.use {
                        it.readBytes()
                    } ?: return@forEach
                    runCatching {
                        val plain = FamilyCrypto.decrypt(s.password!!, bytes)
                        val data = FamilyPackage.parse(plain)
                        val report = engine.merge(data)
                        merged = merged?.let { combine(it, report) } ?: report
                    }
                    dataStore.markFamilyFileSeen(seenKey)
                }
            merged ?: FamilyMergeReport()
        }
    }

    /** Проверка при старте приложения / кнопке «Обновить». */
    suspend fun syncFolder(): Result<FamilyMergeReport> {
        val s = dataStore.familySettings.first()
        if (!s.enabled || FamilySyncMethod.from(s.syncMethod) != FamilySyncMethod.FOLDER) {
            return Result.success(FamilyMergeReport())
        }
        return importFromFolder()
    }

    // ── Manual file exchange ─────────────────────────────────────────

    open suspend fun exportToFile(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encrypted = buildEncryptedPackage() ?: error("family mode not configured")
            context.contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(encrypted)
            } ?: error("cannot open output")
        }
    }

    open suspend fun importFromFile(uri: Uri): Result<FamilyMergeReport> = withContext(Dispatchers.IO) {
        runCatching {
            val s = requireCredentials()
            val bytes = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes()
            } ?: error("cannot read file")
            val plain = FamilyCrypto.decrypt(s.password!!, bytes)
            val data = FamilyPackage.parse(plain)
            engine.merge(data)
        }
    }

    // ── Wi-Fi P2P ────────────────────────────────────────────────────

    open suspend fun discoverDevices() = p2p.discoverDevices()

    /**
     * Синхронизация по Wi-Fi. Ошибки валидации (нет имени/пароля,
     * семейный режим выключен) возвращаются как Result.failure —
     * без неперехваченных исключений.
     */
    open suspend fun syncP2P(): Result<FamilyMergeReport> {
        return runCatching {
            val s = requireCredentials()
            var merged: FamilyMergeReport? = null
            val result = p2p.syncNow(
                password = s.password!!,
                packageProvider = { buildEncryptedPackage() ?: ByteArray(0) },
                onPackage = { encrypted ->
                    runCatching {
                        val plain = FamilyCrypto.decrypt(s.password!!, encrypted)
                        val data = FamilyPackage.parse(plain)
                        val report = engine.merge(data)
                        merged = merged?.let { combine(it, report) } ?: report
                    }
                }
            )
            result.getOrThrow()
            merged ?: FamilyMergeReport()
        }
    }

    // ── Scheduling ───────────────────────────────────────────────────

    /** Отложенный экспорт после изменений (дебаунс ~7 сек). */
    fun scheduleExport() {
        runCatching {
            val request = OneTimeWorkRequestBuilder<FamilySyncWorker>()
                .setInitialDelay(7, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                FamilySyncWorker.WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    private fun combine(a: FamilyMergeReport, b: FamilyMergeReport) = FamilyMergeReport(
        accountsAdded = a.accountsAdded + b.accountsAdded,
        accountsUpdated = a.accountsUpdated + b.accountsUpdated,
        categoriesAdded = a.categoriesAdded + b.categoriesAdded,
        transactionsAdded = a.transactionsAdded + b.transactionsAdded,
        transactionsUpdated = a.transactionsUpdated + b.transactionsUpdated,
        transactionsSkipped = a.transactionsSkipped + b.transactionsSkipped,
        recurringAdded = a.recurringAdded + b.recurringAdded,
        recurringUpdated = a.recurringUpdated + b.recurringUpdated,
        goalsAdded = a.goalsAdded + b.goalsAdded,
        goalsUpdated = a.goalsUpdated + b.goalsUpdated
    )

    companion object {
        fun packageFileName(author: String): String {
            val safe = author.trim()
                .replace(Regex("[^\\w\\-]"), "_")
                .ifEmpty { "user" }
            return "${FamilyPackage.FILE_PREFIX}$safe${FamilyPackage.FILE_SUFFIX}"
        }
    }
}
