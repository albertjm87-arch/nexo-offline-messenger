package com.nexo.messenger

import android.content.Context

object NexoPreferences {
    private const val PREFS_NAME = "nexo_preferences"
    private const val KEY_APPEARANCE_MODE = "appearance_mode"

    const val ORIGINAL = "original"
    const val AUTOMATIC = "automatic"
    const val CUSTOM = "custom"

    fun getAppearanceMode(context: Context): String {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_APPEARANCE_MODE, ORIGINAL) ?: ORIGINAL
    }

    fun setAppearanceMode(context: Context, mode: String) {
        val validMode = when (mode) {
            AUTOMATIC, CUSTOM -> mode
            else -> ORIGINAL
        }

        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPEARANCE_MODE, validMode)
            .apply()
    }
}
