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
    val INSIGHTS_ENABLED = booleanPreferencesKey("insights_enabled")
    val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
    val AUTO_UPDATE_DOWNLOAD = booleanPreferencesKey("auto_update_download")
    val CACHED_UPDATE_VERSION = stringPreferencesKey("cached_update_version")
    val CACHED_UPDATE_PATH = stringPreferencesKey("cached_update_path")
    val FAMILY_ENABLED = booleanPreferencesKey("family_enabled")
    val FAMILY_AUTHOR = stringPreferencesKey("family_author")
    val FAMILY_PASSWORD = stringPreferencesKey("family_password")
    val FAMILY_SYNC_METHOD = stringPreferencesKey("family_sync_method")
    val FAMILY_FOLDER_URI = stringPreferencesKey("family_folder_uri")
    val FAMILY_SEEN_FILES = stringSetPreferencesKey("family_seen_files")
    val LAST_CATEGORY_ID = stringPreferencesKey("last_category_id")
    val LAST_CATEGORY_TYPE = stringPreferencesKey("last_category_type")
    val LAST_ACCOUNT_ID = stringPreferencesKey("last_account_id")
}
