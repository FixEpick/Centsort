package com.centsort.app.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.centsort.app.domain.model.BackupFrequency
import com.centsort.app.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "centsort_settings"
)

data class BackupSettings(
    val folderUri: String?,
    val lastBackupAt: Long?,
    val frequency: BackupFrequency,
    val lastNotifiedAt: Long?
)

data class UserPreferences(
    val pinHash: String?,
    val biometricEnabled: Boolean,
    val themeMode: ThemeMode,
    val onboardingCompleted: Boolean
)

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.settingsDataStore

    val backupSettings: Flow<BackupSettings> = dataStore.data.map { prefs ->
        BackupSettings(
            folderUri = prefs[PreferencesKeys.BACKUP_FOLDER_URI],
            lastBackupAt = prefs[PreferencesKeys.LAST_BACKUP_AT],
            frequency = prefs[PreferencesKeys.BACKUP_FREQUENCY]
                ?.let { runCatching { BackupFrequency.valueOf(it) }.getOrNull() }
                ?: BackupFrequency.OFF,
            lastNotifiedAt = prefs[PreferencesKeys.LAST_NOTIFIED_AT]
        )
    }

    suspend fun setBackupFolder(uri: String?) {
        dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(PreferencesKeys.BACKUP_FOLDER_URI)
            } else {
                prefs[PreferencesKeys.BACKUP_FOLDER_URI] = uri
            }
        }
    }

    suspend fun setFrequency(freq: BackupFrequency) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.BACKUP_FREQUENCY] = freq.name
        }
    }

    suspend fun setLastBackupAt(ts: Long) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.LAST_BACKUP_AT] = ts
        }
    }

    suspend fun setLastNotifiedAt(ts: Long) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.LAST_NOTIFIED_AT] = ts
        }
    }

    val userPreferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            pinHash = prefs[PreferencesKeys.PIN_HASH],
            biometricEnabled = prefs[PreferencesKeys.BIOMETRIC_ENABLED] ?: false,
            themeMode = prefs[PreferencesKeys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            onboardingCompleted = prefs[PreferencesKeys.ONBOARDING_COMPLETED] ?: false
        )
    }

    suspend fun setPinHash(hash: String?) {
        dataStore.edit { prefs ->
            if (hash == null) {
                prefs.remove(PreferencesKeys.PIN_HASH)
                prefs[PreferencesKeys.BIOMETRIC_ENABLED] = false
            } else {
                prefs[PreferencesKeys.PIN_HASH] = hash
            }
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.THEME_MODE] = mode.name
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun getNotifiedBudgetAlerts(): Set<String> {
        val prefs = dataStore.data.first()
        return prefs[PreferencesKeys.BUDGET_ALERTS_NOTIFIED] ?: emptySet()
    }

    suspend fun addNotifiedBudgetAlert(key: String) {
        dataStore.edit { prefs ->
            val current = prefs[PreferencesKeys.BUDGET_ALERTS_NOTIFIED] ?: emptySet()
            prefs[PreferencesKeys.BUDGET_ALERTS_NOTIFIED] = current + key
        }
    }

    suspend fun getLastUpdateCheckAt(): Long? {
        val prefs = dataStore.data.first()
        return prefs[PreferencesKeys.LAST_UPDATE_CHECK_AT]
    }

    suspend fun setLastUpdateCheckAt(ts: Long) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.LAST_UPDATE_CHECK_AT] = ts
        }
    }

    suspend fun getSchemaVersion(): Int {
        val prefs = dataStore.data.first()
        val existing = prefs[PreferencesKeys.SCHEMA_VERSION]
        if (existing != null) return existing
        dataStore.edit { it[PreferencesKeys.SCHEMA_VERSION] = 1 }
        return 1
    }
}
