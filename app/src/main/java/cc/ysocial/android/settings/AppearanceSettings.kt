package cc.ysocial.android.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * The Appearance settings, saved on the device so they survive restarts. The values are Compose
 * state, so changing them re-themes the app straight away. Without [prefs] (previews) the values
 * live in memory only.
 */
class AppearanceSettings private constructor(
    private val prefs: SharedPreferences?,
    themeMode: ThemeMode,
    oledDark: Boolean,
    showHiddenTabs: Boolean = false,
) {
    constructor(context: Context) : this(context.getSharedPreferences("appearance", Context.MODE_PRIVATE))

    private constructor(prefs: SharedPreferences) : this(
        prefs = prefs,
        themeMode = prefs.getString(KEY_THEME, null)
            ?.let { saved -> ThemeMode.entries.firstOrNull { it.name == saved } }
            ?: ThemeMode.System,
        oledDark = prefs.getBoolean(KEY_OLED, false),
        showHiddenTabs = prefs.getBoolean(KEY_HIDDEN_TABS, false),
    )

    var themeMode by mutableStateOf(themeMode)
        private set

    /** Pure black instead of dark grey whenever the app is dark. */
    var oledDark by mutableStateOf(oledDark)
        private set

    /** A button in the navigation for the shortcuts that aren't in it. */
    var showHiddenTabs by mutableStateOf(showHiddenTabs)
        private set

    fun updateShowHiddenTabs(show: Boolean) {
        showHiddenTabs = show
        prefs?.edit { putBoolean(KEY_HIDDEN_TABS, show) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs?.edit { putString(KEY_THEME, mode.name) }
    }

    fun updateOledDark(enabled: Boolean) {
        oledDark = enabled
        prefs?.edit { putBoolean(KEY_OLED, enabled) }
    }

    companion object {
        private const val KEY_THEME = "theme"
        private const val KEY_OLED = "oled_dark"
        private const val KEY_HIDDEN_TABS = "show_hidden_tabs"

        /** In-memory settings for @Preview: nothing is read from or written to the device. */
        fun inMemory(themeMode: ThemeMode = ThemeMode.System, oledDark: Boolean = false) =
            AppearanceSettings(prefs = null, themeMode = themeMode, oledDark = oledDark)
    }
}

/** Whether the app should currently be dark, following the system when the mode is System. */
@Composable
fun AppearanceSettings.isDark(): Boolean = when (themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}
