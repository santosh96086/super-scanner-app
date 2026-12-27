package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "super_scanner_prefs")

data class AppPreferences(
    val language: String = "en",
    val themeMode: String = "system",
    val defaultSaveLocation: String = "local",
    val scannerQuality: String = "hd",
    val pdfCompression: String = "medium",
    val notificationsEnabled: Boolean = true
)

class PreferencesManager(private val context: Context) {
    private val keyLang = stringPreferencesKey("language")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keySaveLoc = stringPreferencesKey("default_save_location")
    private val keyScanQ = stringPreferencesKey("scanner_quality")
    private val keyPdfComp = stringPreferencesKey("pdf_compression")
    private val keyNotif = booleanPreferencesKey("notifications_enabled")

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            language = prefs[keyLang] ?: "en",
            themeMode = prefs[keyTheme] ?: "system",
            defaultSaveLocation = prefs[keySaveLoc] ?: "local",
            scannerQuality = prefs[keyScanQ] ?: "hd",
            pdfCompression = prefs[keyPdfComp] ?: "medium",
            notificationsEnabled = prefs[keyNotif] ?: true
        )
    }

    suspend fun setLanguage(value: String) {
        context.dataStore.edit { it[keyLang] = if (value == "hi") "hi" else "en" }
    }

    suspend fun setThemeMode(value: String) {
        context.dataStore.edit { it[keyTheme] = value }
    }

    suspend fun setDefaultSaveLocation(value: String) {
        context.dataStore.edit { it[keySaveLoc] = value }
    }

    suspend fun setScannerQuality(value: String) {
        context.dataStore.edit { it[keyScanQ] = value }
    }

    suspend fun setPdfCompression(value: String) {
        context.dataStore.edit { it[keyPdfComp] = value }
    }

    suspend fun setNotificationsEnabled(value: Boolean) {
        context.dataStore.edit { it[keyNotif] = value }
    }
}
