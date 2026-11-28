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
    val maxConcurrentDownloads: Int = 2
)

@Singleton
class AudiofyPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("audiofy_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<ScannerSettings> = _settings.asStateFlow()

    private fun loadSettings(): ScannerSettings = ScannerSettings(
        minDurationSeconds = prefs.getInt(KEY_MIN_DURATION_SEC, 15),
        excludeWhatsAppAndRecordings = prefs.getBoolean(KEY_EXCLUDE_VOICE, true),
        maxConcurrentDownloads = prefs.getInt(KEY_MAX_WORKERS, 2)
    )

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
        val clamped = count.coerceIn(1, 3)
        prefs.edit().putInt(KEY_MAX_WORKERS, clamped).apply()
        _settings.value = _settings.value.copy(maxConcurrentDownloads = clamped)
    }

    companion object {
        private const val KEY_MIN_DURATION_SEC = "min_duration_sec"
        private const val KEY_EXCLUDE_VOICE = "exclude_voice"
        private const val KEY_MAX_WORKERS = "max_workers"
    }
}
