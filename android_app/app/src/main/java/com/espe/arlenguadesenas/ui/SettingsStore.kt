package com.espe.arlenguadesenas.ui

import android.content.Context

/** Guarda los ajustes de la app en el dispositivo (SharedPreferences). */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("lsec_settings", Context.MODE_PRIVATE)

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(value) { prefs.edit().putBoolean(KEY_HAPTIC, value).apply() }

    var autoSpeak: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SPEAK, false)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_SPEAK, value).apply() }

    var teamToolsEnabled: Boolean
        get() = prefs.getBoolean(KEY_TEAM_TOOLS, false)
        set(value) { prefs.edit().putBoolean(KEY_TEAM_TOOLS, value).apply() }

    private companion object {
        const val KEY_HAPTIC = "haptic_enabled"
        const val KEY_AUTO_SPEAK = "auto_speak"
        const val KEY_TEAM_TOOLS = "team_tools"
    }
}
