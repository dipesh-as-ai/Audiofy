package com.audiofy.app.data.local

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ScannerSettings(
    val minDurationSeconds: Int = 15,
    val excludeWhatsAppAndRecordings: Boolean = true,
    val maxConcurrentDownloads: Int = 3
)

@Singleton
class AudiofyPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("audiofy_prefs", Context.MODE_PRIVATE)

    init {
        // The optional Spotify Web API keys were removed in 1.0.1; wipe any stored secrets.
        if (prefs.contains(LEGACY_KEY_CLIENT_ID) || prefs.contains(LEGACY_KEY_CLIENT_SECRET)) {
            prefs.edit().remove(LEGACY_KEY_CLIENT_ID).remove(LEGACY_KEY_CLIENT_SECRET).apply()
        }
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<ScannerSettings> = _settings.asStateFlow()

    private fun loadSettings(): ScannerSettings = ScannerSettings(
        minDurationSeconds = prefs.getInt(KEY_MIN_DURATION_SEC, 15),
        excludeWhatsAppAndRecordings = prefs.getBoolean(KEY_EXCLUDE_VOICE, true),
        maxConcurrentDownloads = prefs.getInt(KEY_MAX_WORKERS, 3)
    )

    private val _themeId = MutableStateFlow(prefs.getString(KEY_THEME, null) ?: DEFAULT_THEME)
    val themeId: StateFlow<String> = _themeId.asStateFlow()

    fun setThemeId(id: String) {
        prefs.edit().putString(KEY_THEME, id).apply()
        _themeId.value = id
    }

    fun setMinDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 120)
        prefs.edit().putInt(KEY_MIN_DURATION_SEC, clamped).apply()
        _settings.value = _settings.value.copy(minDurationSeconds = clamped)
    }

    fun setExcludeWhatsAppAndRecordings(exclude: Boolean) {
        prefs.edit().putBoolean(KEY_EXCLUDE_VOICE, exclude).apply()
        _settings.value = _settings.value.copy(excludeWhatsAppAndRecordings = exclude)
    }

    fun setMaxConcurrentDownloads(count: Int) {
        val clamped = count.coerceIn(1, 5)
        prefs.edit().putInt(KEY_MAX_WORKERS, clamped).apply()
        _settings.value = _settings.value.copy(maxConcurrentDownloads = clamped)
    }

    companion object {
        private const val KEY_MIN_DURATION_SEC = "min_duration_sec"
        private const val KEY_EXCLUDE_VOICE = "exclude_voice"
        private const val KEY_MAX_WORKERS = "max_workers"
        private const val KEY_THEME = "theme_id"
        const val DEFAULT_THEME = "purple_night"
        private const val LEGACY_KEY_CLIENT_ID = "spotify_client_id"
        private const val LEGACY_KEY_CLIENT_SECRET = "spotify_client_secret"
    }
}
