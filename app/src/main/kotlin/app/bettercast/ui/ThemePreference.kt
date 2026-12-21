package app.bettercast.ui

import android.content.Context

/**
 * The user's explicit light/dark choice. Absent until the user first taps the toggle, so a fresh
 * install follows the Android system theme; once saved, it is respected over system changes.
 */
internal class ThemePreference(context: Context) {
    private val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** null = no choice yet (follow the system); true = dark; false = light. */
    fun read(): Boolean? = if (prefs.contains(KEY)) prefs.getBoolean(KEY, false) else null

    fun save(dark: Boolean) {
        prefs.edit().putBoolean(KEY, dark).apply()
    }

    private companion object { const val KEY = "dark_theme" }
}
