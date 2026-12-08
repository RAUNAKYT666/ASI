package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.asiSettingsDataStore by preferencesDataStore(name = "asi_manager_settings")

data class AsiSettingsState(
    val autoSaveToLibrary: Boolean = true,
    val strictZipValidation: Boolean = true,
    val extractAppIcons: Boolean = true,
    val maxBinaryReadMb: Int = 32
)

class SettingsPreferences(private val context: Context) {

    private object Keys {
        val AUTO_SAVE = booleanPreferencesKey("auto_save_to_library")
        val STRICT_ZIP = booleanPreferencesKey("strict_zip_validation")
        val EXTRACT_ICONS = booleanPreferencesKey("extract_app_icons")
        val MAX_BINARY_MB = intPreferencesKey("max_binary_read_mb")
    }

    val settingsFlow: Flow<AsiSettingsState> = context.asiSettingsDataStore.data.map { prefs ->
        AsiSettingsState(
            autoSaveToLibrary = prefs[Keys.AUTO_SAVE] ?: true,
            strictZipValidation = prefs[Keys.STRICT_ZIP] ?: true,
            extractAppIcons = prefs[Keys.EXTRACT_ICONS] ?: true,
            maxBinaryReadMb = prefs[Keys.MAX_BINARY_MB] ?: 32
        )
    }

    suspend fun setAutoSave(enabled: Boolean) {
        context.asiSettingsDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setStrictZipValidation(enabled: Boolean) {
        context.asiSettingsDataStore.edit { it[Keys.STRICT_ZIP] = enabled }
    }

    suspend fun setExtractIcons(enabled: Boolean) {
        context.asiSettingsDataStore.edit { it[Keys.EXTRACT_ICONS] = enabled }
    }

    suspend fun setMaxBinaryReadMb(megabytes: Int) {
        context.asiSettingsDataStore.edit { it[Keys.MAX_BINARY_MB] = megabytes.coerceIn(8, 64) }
    }
}
