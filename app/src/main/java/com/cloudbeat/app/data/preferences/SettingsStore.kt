package com.cloudbeat.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cloudbeat.app.data.model.AccentPreset
import com.cloudbeat.app.data.model.AppSettings
import com.cloudbeat.app.data.model.AppThemeMode
import com.cloudbeat.app.data.model.FormatUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cloudbeat_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val API_KEY = stringPreferencesKey("api_key")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only")
        val AUTO_CACHE = booleanPreferencesKey("auto_cache")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val mode = prefs[Keys.THEME_MODE]
            ?.let { raw -> AppThemeMode.entries.firstOrNull { it.name == raw } }
            ?: AppThemeMode.DARK
        val accent = prefs[Keys.ACCENT_PRESET]
            ?.let { raw -> AccentPreset.entries.firstOrNull { it.name == raw } }
            ?: AccentPreset.CRIMSON
        AppSettings(
            serverUrl = prefs[Keys.SERVER_URL].orEmpty(),
            apiKey = prefs[Keys.API_KEY].orEmpty(),
            offlineOnly = prefs[Keys.OFFLINE_ONLY] ?: false,
            autoCache = prefs[Keys.AUTO_CACHE] ?: true,
            themeMode = mode,
            accentPreset = accent
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun saveServer(serverUrl: String, apiKey: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = FormatUtils.normalizeServerUrl(serverUrl)
            prefs[Keys.API_KEY] = apiKey.trim()
        }
    }

    suspend fun setOfflineOnly(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.OFFLINE_ONLY] = enabled
        }
    }

    suspend fun setAutoCache(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_CACHE] = enabled
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCENT_PRESET] = preset.name
        }
    }
}
