package com.nexo.messenger

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

object NexoPreferences {
    private const val PREFS_NAME = "nexo_preferences"

    private const val KEY_APPEARANCE_MODE = "appearance_mode"
    private const val KEY_DEFERRED_MESSAGE_TTL = "deferred_message_ttl"
    private const val KEY_AUTO_ARCHIVE_DELAY = "auto_archive_delay"
    private const val KEY_DEVICE_DISCOVERY_MODE = "device_discovery_mode"
    const val DEVICE_DISCOVERY_MANUAL = "manual"
    const val DEVICE_DISCOVERY_AUTOMATIC = "automatic"
    const val NEVER_AUTO_ARCHIVE = 0L
    const val DEFAULT_AUTO_ARCHIVE_DELAY = 24L * 60 * 60 * 1000
    const val NO_EXPIRATION = 0L
    const val DEFAULT_DEFERRED_MESSAGE_TTL = 7L * 24 * 60 * 60 * 1000
    private const val KEY_THEME_BACKGROUND = "theme_background"
    private const val KEY_THEME_SURFACE = "theme_surface"
    private const val KEY_THEME_PRIMARY = "theme_primary"
    private const val KEY_THEME_TEXT = "theme_text"
    private const val KEY_THEME_MUTED_TEXT = "theme_muted_text"
    private const val KEY_THEME_GLASS_LINE = "theme_glass_line"
    private const val KEY_THEME_ACCENT = "theme_accent"

    const val ORIGINAL = "original"
    const val AUTOMATIC = "automatic"
    const val CUSTOM = "custom"

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    fun getDeviceDiscoveryMode(context: Context): String {
        return when (
            preferences(context).getString(
                KEY_DEVICE_DISCOVERY_MODE,
                DEVICE_DISCOVERY_MANUAL
            )
        ) {
            DEVICE_DISCOVERY_AUTOMATIC -> DEVICE_DISCOVERY_AUTOMATIC
            else -> DEVICE_DISCOVERY_MANUAL
        }
    }

    fun setDeviceDiscoveryMode(context: Context, mode: String) {
        require(
            mode == DEVICE_DISCOVERY_MANUAL ||
                mode == DEVICE_DISCOVERY_AUTOMATIC
        ) { "Modo de búsqueda no válido." }

        preferences(context).edit()
            .putString(KEY_DEVICE_DISCOVERY_MODE, mode)
            .apply()
    }

    fun getAppearanceMode(context: Context): String {
        val savedMode = preferences(context)
            .getString(KEY_APPEARANCE_MODE, ORIGINAL)

        return when (savedMode) {
            AUTOMATIC -> AUTOMATIC
            CUSTOM -> CUSTOM
            else -> ORIGINAL
        }
    }

    fun setAppearanceMode(context: Context, mode: String) {
        val validMode = when (mode) {
            AUTOMATIC, CUSTOM -> mode
            else -> ORIGINAL
        }

        preferences(context).edit()
            .putString(KEY_APPEARANCE_MODE, validMode)
            .apply()
    }

    fun getDeferredMessageTtl(context: Context): Long {
        val saved = preferences(context).getLong(
            KEY_DEFERRED_MESSAGE_TTL,
            DEFAULT_DEFERRED_MESSAGE_TTL
        )

        return if (
            saved == NO_EXPIRATION ||
            saved in listOf(
                1L, 6L, 12L, 24L
            ).map { it * 60 * 60 * 1000 } ||
            saved in listOf(3L, 7L, 15L, 30L).map {
                it * 24 * 60 * 60 * 1000
            }
        ) saved else DEFAULT_DEFERRED_MESSAGE_TTL
    }

    fun setDeferredMessageTtl(context: Context, durationMillis: Long) {
        val validDurations = listOf(
            1L, 6L, 12L, 24L
        ).map { it * 60 * 60 * 1000 } +
            listOf(3L, 7L, 15L, 30L).map {
                it * 24 * 60 * 60 * 1000
            } + NO_EXPIRATION

        require(durationMillis in validDurations) {
            "La duración seleccionada no es válida."
        }

        preferences(context).edit()
            .putLong(KEY_DEFERRED_MESSAGE_TTL, durationMillis)
            .apply()
    }

    fun getAutoArchiveDelay(context: Context): Long {
        val saved = preferences(context).getLong(
            KEY_AUTO_ARCHIVE_DELAY,
            DEFAULT_AUTO_ARCHIVE_DELAY
        )

        val validDurations = listOf(
            24L * 60 * 60 * 1000,
            48L * 60 * 60 * 1000,
            7L * 24 * 60 * 60 * 1000,
            NEVER_AUTO_ARCHIVE
        )

        return if (saved in validDurations) saved else DEFAULT_AUTO_ARCHIVE_DELAY
    }

    fun setAutoArchiveDelay(context: Context, durationMillis: Long) {
        val validDurations = listOf(
            24L * 60 * 60 * 1000,
            48L * 60 * 60 * 1000,
            7L * 24 * 60 * 60 * 1000,
            NEVER_AUTO_ARCHIVE
        )

        require(durationMillis in validDurations) {
            "El tiempo de archivado seleccionado no es válido."
        }

        preferences(context).edit()
            .putLong(KEY_AUTO_ARCHIVE_DELAY, durationMillis)
            .apply()
    }

    fun savePalette(context: Context, palette: NexoPalette) {
        preferences(context).edit()
            .putInt(KEY_THEME_BACKGROUND, palette.background.toArgb())
            .putInt(KEY_THEME_SURFACE, palette.surface.toArgb())
            .putInt(KEY_THEME_PRIMARY, palette.primary.toArgb())
            .putInt(KEY_THEME_TEXT, palette.text.toArgb())
            .putInt(KEY_THEME_MUTED_TEXT, palette.mutedText.toArgb())
            .putInt(KEY_THEME_GLASS_LINE, palette.glassLine.toArgb())
            .putInt(KEY_THEME_ACCENT, palette.accent.toArgb())
            .apply()
    }

    fun saveAutomaticPalette(context: Context, palette: NexoPalette) {
        preferences(context).edit()
            .putString(KEY_APPEARANCE_MODE, AUTOMATIC)
            .putInt(KEY_THEME_BACKGROUND, palette.background.toArgb())
            .putInt(KEY_THEME_SURFACE, palette.surface.toArgb())
            .putInt(KEY_THEME_PRIMARY, palette.primary.toArgb())
            .putInt(KEY_THEME_TEXT, palette.text.toArgb())
            .putInt(KEY_THEME_MUTED_TEXT, palette.mutedText.toArgb())
            .putInt(KEY_THEME_GLASS_LINE, palette.glassLine.toArgb())
            .putInt(KEY_THEME_ACCENT, palette.accent.toArgb())
            .apply()
    }

    fun getSavedPalette(context: Context): NexoPalette? {
        val prefs = preferences(context)

        val requiredKeys = listOf(
            KEY_THEME_BACKGROUND,
            KEY_THEME_SURFACE,
            KEY_THEME_PRIMARY,
            KEY_THEME_TEXT,
            KEY_THEME_MUTED_TEXT,
            KEY_THEME_GLASS_LINE,
            KEY_THEME_ACCENT
        )

        if (!requiredKeys.all { prefs.contains(it) }) {
            return null
        }

        return NexoPalette(
            background = Color(prefs.getInt(KEY_THEME_BACKGROUND, 0)),
            surface = Color(prefs.getInt(KEY_THEME_SURFACE, 0)),
            primary = Color(prefs.getInt(KEY_THEME_PRIMARY, 0)),
            text = Color(prefs.getInt(KEY_THEME_TEXT, 0)),
            mutedText = Color(prefs.getInt(KEY_THEME_MUTED_TEXT, 0)),
            glassLine = Color(prefs.getInt(KEY_THEME_GLASS_LINE, 0)),
            accent = Color(prefs.getInt(KEY_THEME_ACCENT, 0))
        )
    }

    fun clearSavedPalette(context: Context) {
        preferences(context).edit()
            .remove(KEY_THEME_BACKGROUND)
            .remove(KEY_THEME_SURFACE)
            .remove(KEY_THEME_PRIMARY)
            .remove(KEY_THEME_TEXT)
            .remove(KEY_THEME_MUTED_TEXT)
            .remove(KEY_THEME_GLASS_LINE)
            .remove(KEY_THEME_ACCENT)
            .apply()
    }
}
