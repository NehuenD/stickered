package com.stickered.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val language: AppLanguage = AppLanguage.ES_AR,
    val publisher: String = "Stickered",
    val outlineEnabled: Boolean = true,
    val outlineWidth: Int = 8,
    val outlineColor: Long = 0xFFFFFFFF,
    val margin: Int = 16,
    val autoCutout: Boolean = false,
    val defaultEmoji: String = "\uD83D\uDE42",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
) {
    val marginSafe: Int get() = margin.coerceIn(0, 96)
    val outlineSafe: Int get() = outlineWidth.coerceIn(2, 18)
}

enum class AppLanguage(val tag: String) {
    ES_AR("es-AR"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag == tag } ?: ES_AR
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Tiny reactive wrapper around SharedPreferences (no DataStore dependency needed). */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("stickered_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    val value: AppSettings get() = _state.value

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        prefs.edit()
            .putString("language", next.language.tag)
            .putString("publisher", next.publisher)
            .putBoolean("outlineEnabled", next.outlineEnabled)
            .putInt("outlineWidth", next.outlineWidth)
            .putLong("outlineColor", next.outlineColor)
            .putInt("margin", next.margin)
            .putBoolean("autoCutout", next.autoCutout)
            .putString("defaultEmoji", next.defaultEmoji)
            .putInt("themeMode", next.themeMode.ordinal)
            .apply()
        _state.value = next
    }

    private fun read(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            language = AppLanguage.fromTag(prefs.getString("language", AppLanguage.ES_AR.tag)),
            publisher = prefs.getString("publisher", defaults.publisher) ?: defaults.publisher,
            outlineEnabled = prefs.getBoolean("outlineEnabled", defaults.outlineEnabled),
            outlineWidth = prefs.getInt("outlineWidth", defaults.outlineWidth),
            outlineColor = prefs.getLong("outlineColor", defaults.outlineColor),
            margin = prefs.getInt("margin", defaults.margin),
            autoCutout = prefs.getBoolean("autoCutout", defaults.autoCutout),
            defaultEmoji = prefs.getString("defaultEmoji", defaults.defaultEmoji) ?: defaults.defaultEmoji,
            themeMode = ThemeMode.entries.getOrElse(prefs.getInt("themeMode", 0)) { ThemeMode.SYSTEM },
        )
    }
}
