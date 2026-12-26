package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.network.NetworkUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "smart_share_settings")

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

data class AppSettings(
    val deviceName: String = NetworkUtils.defaultDeviceName(),
    val preferredPort: Int = 8080,
    val requirePin: Boolean = false,
    val pinCode: String = "4289",
    val autoStartServer: Boolean = true,
    val keepScreenOn: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val PREFERRED_PORT = intPreferencesKey("preferred_port")
        val REQUIRE_PIN = booleanPreferencesKey("require_pin")
        val PIN_CODE = stringPreferencesKey("pin_code")
        val AUTO_START = booleanPreferencesKey("auto_start")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            deviceName = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() }
                ?: NetworkUtils.defaultDeviceName(),
            preferredPort = (prefs[Keys.PREFERRED_PORT] ?: 8080).coerceIn(1024, 65535),
            requirePin = prefs[Keys.REQUIRE_PIN] ?: false,
            pinCode = prefs[Keys.PIN_CODE]?.takeIf { it.length == 4 } ?: "4289",
            autoStartServer = prefs[Keys.AUTO_START] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE])
        )
    }

    suspend fun updateDeviceName(name: String) {
        val cleaned = name.trim().take(32)
        if (cleaned.isNotEmpty()) {
            context.settingsDataStore.edit { it[Keys.DEVICE_NAME] = cleaned }
        }
    }

    suspend fun updatePreferredPort(port: Int) {
        if (port in 1024..65535) {
            context.settingsDataStore.edit { it[Keys.PREFERRED_PORT] = port }
        }
    }

    suspend fun updatePinConfig(required: Boolean, pinCode: String) {
        context.settingsDataStore.edit {
            it[Keys.REQUIRE_PIN] = required
            if (pinCode.length == 4 && pinCode.all(Char::isDigit)) {
                it[Keys.PIN_CODE] = pinCode
            }
        }
    }

    suspend fun updateAutoStart(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_START] = enabled }
    }

    suspend fun updateKeepScreenOn(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }
}
