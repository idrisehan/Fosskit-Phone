package com.fosskit.phone.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fosskit.phone.ui.theme.FosskitThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.fosskit.phone.ui.theme.FosskitAccentColor

private val Context.dataStore by preferencesDataStore(name = "fosskit_phone_prefs")

data class AppSettings(
    val themeMode: FosskitThemeMode = FosskitThemeMode.OLED,
    val accentColor: FosskitAccentColor = FosskitAccentColor.MONOCHROME,
    val groupCalls: Boolean = true,
    val confirmBeforeCall: Boolean = false,
    val dialpadVibrate: Boolean = true,
    val dialpadBeep: Boolean = false,
    val openDialpadOnStart: Boolean = false
)

class PreferencesManager(private val context: Context) {

    companion object {
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR_KEY = stringPreferencesKey("accent_color")
        val GROUP_CALLS_KEY = booleanPreferencesKey("group_calls")
        val CONFIRM_BEFORE_CALL_KEY = booleanPreferencesKey("confirm_before_call")
        val DIALPAD_VIBRATE_KEY = booleanPreferencesKey("dialpad_vibrate")
        val DIALPAD_BEEP_KEY = booleanPreferencesKey("dialpad_beep")
        val OPEN_DIALPAD_ON_START_KEY = booleanPreferencesKey("open_dialpad_on_start")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val savedTheme = prefs[THEME_MODE_KEY] ?: FosskitThemeMode.OLED.name
        val savedAccent = prefs[ACCENT_COLOR_KEY] ?: FosskitAccentColor.MONOCHROME.name
        AppSettings(
            themeMode = runCatching { FosskitThemeMode.valueOf(savedTheme) }.getOrDefault(FosskitThemeMode.OLED),
            accentColor = runCatching { FosskitAccentColor.valueOf(savedAccent) }.getOrDefault(FosskitAccentColor.MONOCHROME),
            groupCalls = prefs[GROUP_CALLS_KEY] ?: true,
            confirmBeforeCall = prefs[CONFIRM_BEFORE_CALL_KEY] ?: false,
            dialpadVibrate = prefs[DIALPAD_VIBRATE_KEY] ?: true,
            dialpadBeep = prefs[DIALPAD_BEEP_KEY] ?: false,
            openDialpadOnStart = prefs[OPEN_DIALPAD_ON_START_KEY] ?: false
        )
    }

    suspend fun setAccentColor(accent: FosskitAccentColor) {
        context.dataStore.edit { prefs ->
            prefs[ACCENT_COLOR_KEY] = accent.name
        }
    }

    val themeModeFlow: Flow<FosskitThemeMode> = settingsFlow.map { it.themeMode }

    suspend fun setThemeMode(mode: FosskitThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = mode.name
        }
    }

    suspend fun setBoolean(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[key] = value
        }
    }
}