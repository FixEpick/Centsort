package com.centsort.app.data.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey

object PreferencesKeys {
    val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
    val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    val BACKUP_FREQUENCY = stringPreferencesKey("backup_frequency")
    val LAST_NOTIFIED_AT = longPreferencesKey("last_notified_at")
    val SCHEMA_VERSION = intPreferencesKey("schema_version")
    val PIN_HASH = stringPreferencesKey("pin_hash")
    val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val BUDGET_ALERTS_NOTIFIED = stringSetPreferencesKey("budget_alerts_notified")
    val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
}
