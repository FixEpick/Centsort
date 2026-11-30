package com.centsort.app.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.merchantAliasDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "centsort_merchant_aliases"
)

/** Одна запись памяти контрагентов: signature → имя + категория. */
data class MerchantAlias(
    val name: String,
    val categoryId: String?
)

/** Чистый кодек «signature<TAB>name<TAB>categoryId» построчно — для тестов. */
object MerchantAliasCodec {
    fun encode(aliases: Map<String, MerchantAlias>): String =
        aliases.entries.joinToString("\n") { (sig, a) ->
            "$sig\t${a.name}\t${a.categoryId.orEmpty()}"
        }

    fun decode(raw: String?): Map<String, MerchantAlias> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 2) return@mapNotNull null
                val sig = parts[0].trim()
                val name = parts[1].trim()
                if (sig.isEmpty() || name.isEmpty()) return@mapNotNull null
                sig to MerchantAlias(
                    name = name,
                    categoryId = parts.getOrNull(2)?.trim()?.ifEmpty { null }
                )
            }
            .toMap()
    }
}

/**
 * Локальная память «сырой OCR-мерчант → исправленное имя + категория».
 * Хранится в DataStore (не в Room) — алиасы не являются финансовыми данными
 * и не требуют SQLCipher; переживают переустановку БД-шифрования не нужно.
 */
@Singleton
class MerchantAliasStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.merchantAliasDataStore
    private val key = stringPreferencesKey("aliases")

    suspend fun all(): Map<String, MerchantAlias> =
        dataStore.data.map { MerchantAliasCodec.decode(it[key]) }.first()

    suspend fun resolve(signature: String): MerchantAlias? {
        if (signature.isEmpty()) return null
        return all()[signature]
    }

    suspend fun put(signature: String, name: String, categoryId: String?) {
        if (signature.isEmpty() || name.isBlank()) return
        dataStore.edit { prefs ->
            val map = MerchantAliasCodec.decode(prefs[key]).toMutableMap()
            map[signature] = MerchantAlias(name.trim(), categoryId)
            prefs[key] = MerchantAliasCodec.encode(map)
        }
    }
}
