package com.audiofy.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.audiofy.app.data.taste.MusicTaste
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ScannerSettings(
    val minDurationSeconds: Int = 15,
    val excludeWhatsAppAndRecordings: Boolean = true,
    val maxConcurrentDownloads: Int = 3,
    /** Downloads wait for Wi-Fi (or another unmetered network) instead of using mobile data. */
    val wifiOnlyDownloads: Boolean = false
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
        maxConcurrentDownloads = prefs.getInt(KEY_MAX_WORKERS, 3),
        wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY, false)
    )

    private val _themeId = MutableStateFlow(prefs.getString(KEY_THEME, null) ?: DEFAULT_THEME)
    val themeId: StateFlow<String> = _themeId.asStateFlow()

    fun setThemeId(id: String) {
        prefs.edit().putString(KEY_THEME, id).apply()
        _themeId.value = id
    }

    /** User asked for lighter visuals: no bubbles, glow or animated water (2.0 glass UI). */
    private val _reduceEffects = MutableStateFlow(prefs.getBoolean(KEY_REDUCE_EFFECTS, false))
    val reduceEffects: StateFlow<Boolean> = _reduceEffects.asStateFlow()

    fun setReduceEffects(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_EFFECTS, enabled).apply()
        _reduceEffects.value = enabled
    }

    // ---- Growth: review prompt + update check (stored on device only) ----
    val firstOpenAt: Long
        get() = prefs.getLong(KEY_FIRST_OPEN, 0L).takeIf { it > 0L }
            ?: System.currentTimeMillis().also { prefs.edit().putLong(KEY_FIRST_OPEN, it).apply() }
    val songsPlayed: Int get() = prefs.getInt(KEY_SONGS_PLAYED, 0)
    val reviewDismissals: Int get() = prefs.getInt(KEY_REVIEW_DISMISSALS, 0)
    val reviewLastDismissedAt: Long get() = prefs.getLong(KEY_REVIEW_DISMISSED_AT, 0L)
    val hasReviewed: Boolean get() = prefs.getBoolean(KEY_REVIEWED, false)
    var lastUpdateCheckAt: Long
        get() = prefs.getLong(KEY_UPDATE_CHECKED_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_UPDATE_CHECKED_AT, value).apply()
    var dismissedUpdateVersion: String
        get() = prefs.getString(KEY_UPDATE_DISMISSED, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_UPDATE_DISMISSED, value).apply()

    // ---- Recommendations: songs the user marked "Not interested" (normalised song keys) ----
    val notInterestedKeys: Set<String>
        get() = prefs.getStringSet(KEY_NOT_INTERESTED, emptySet()).orEmpty()

    fun addNotInterested(key: String) {
        // Copy: SharedPreferences must not be handed back the set it returned
        val updated = (notInterestedKeys + key).toList().takeLast(500).toSet()
        prefs.edit().putStringSet(KEY_NOT_INTERESTED, updated).apply()
    }

    // ---- Taste picker (2.4): what the user said they like, and whether they've been asked ----
    private val _taste = MutableStateFlow(MusicTaste.decode(prefs.getString(KEY_TASTE, null)))
    val taste: StateFlow<MusicTaste> = _taste.asStateFlow()

    fun setTaste(taste: MusicTaste) {
        prefs.edit().putString(KEY_TASTE, taste.encode()).apply()
        _taste.value = taste
    }

    /** False until the picker was finished or skipped once (new installs and people updating alike). */
    private val _tasteOnboardingDone = MutableStateFlow(prefs.getBoolean(KEY_TASTE_ONBOARDING_DONE, false))
    val tasteOnboardingDone: StateFlow<Boolean> = _tasteOnboardingDone.asStateFlow()

    fun markTasteOnboardingDone() {
        prefs.edit().putBoolean(KEY_TASTE_ONBOARDING_DONE, true).apply()
        _tasteOnboardingDone.value = true
    }

    // ---- Search: what you searched and whose songs you picked from results (tunes ranking) ----
    /** Your last searches, newest first. */
    val recentSearches: List<String>
        get() = prefs.getString(KEY_RECENT_SEARCHES, "").orEmpty().split(LINE).filter { it.isNotBlank() }

    fun addRecentSearch(query: String) {
        val q = query.trim().replace(LINE, ' ')
        if (q.length < 2) return
        val updated = (listOf(q) + recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT_SEARCHES)
        prefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString(LINE.toString())).apply()
    }

    fun clearRecentSearches() = prefs.edit().remove(KEY_RECENT_SEARCHES).apply()

    /** Artist → how many times you picked one of their songs from search results. */
    val searchPickedArtists: Map<String, Int>
        get() = prefs.getString(KEY_SEARCH_ARTISTS, "").orEmpty().split(LINE).mapNotNull { line ->
            val tab = line.lastIndexOf(TAB)
            if (tab <= 0) null else line.substring(0, tab) to (line.substring(tab + 1).toIntOrNull() ?: return@mapNotNull null)
        }.toMap()

    fun addSearchPickedArtist(artist: String) {
        val a = artist.trim().replace(LINE, ' ').replace(TAB, ' ')
        if (a.isBlank()) return
        val counts = LinkedHashMap(searchPickedArtists)
        counts[a] = (counts[a] ?: 0) + 1
        val kept = counts.entries.sortedByDescending { it.value }.take(MAX_SEARCH_ARTISTS)
        prefs.edit().putString(KEY_SEARCH_ARTISTS, kept.joinToString(LINE.toString()) { "${it.key}$TAB${it.value}" }).apply()
    }

    fun incrementSongsPlayed() = prefs.edit().putInt(KEY_SONGS_PLAYED, songsPlayed + 1).apply()
    fun markReviewed() = prefs.edit().putBoolean(KEY_REVIEWED, true).apply()
    fun dismissReviewPrompt() = prefs.edit()
        .putInt(KEY_REVIEW_DISMISSALS, reviewDismissals + 1)
        .putLong(KEY_REVIEW_DISMISSED_AT, System.currentTimeMillis())
        .apply()

    // ---- Library layout ----
    var librarySort: String
        get() = prefs.getString(KEY_LIBRARY_SORT, "recents") ?: "recents"
        set(value) = prefs.edit().putString(KEY_LIBRARY_SORT, value).apply()
    var libraryGrid: Boolean
        get() = prefs.getBoolean(KEY_LIBRARY_GRID, false)
        set(value) = prefs.edit().putBoolean(KEY_LIBRARY_GRID, value).apply()

    fun setMinDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 120)
        prefs.edit().putInt(KEY_MIN_DURATION_SEC, clamped).apply()
        _settings.value = _settings.value.copy(minDurationSeconds = clamped)
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _settings.value = _settings.value.copy(wifiOnlyDownloads = enabled)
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
        private const val KEY_WIFI_ONLY = "downloads_wifi_only"
        private const val KEY_THEME = "theme_id"
        private const val KEY_NOT_INTERESTED = "recs_not_interested"
        private const val KEY_LIBRARY_SORT = "library_sort"
        private const val KEY_LIBRARY_GRID = "library_grid"
        private const val KEY_FIRST_OPEN = "first_open_at"
        private const val KEY_SONGS_PLAYED = "songs_played"
        private const val KEY_REVIEW_DISMISSALS = "review_dismissals"
        private const val KEY_REVIEW_DISMISSED_AT = "review_dismissed_at"
        private const val KEY_REVIEWED = "has_reviewed"
        private const val KEY_UPDATE_CHECKED_AT = "update_checked_at"
        private const val KEY_UPDATE_DISMISSED = "update_dismissed_version"
        private const val KEY_REDUCE_EFFECTS = "reduce_effects"
        private const val KEY_TASTE = "music_taste"
        /** v2 (2.4.3): languages only; everyone is asked once more. */
        private const val KEY_TASTE_ONBOARDING_DONE = "taste_onboarding_v2"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val KEY_SEARCH_ARTISTS = "search_picked_artists"
        private const val MAX_RECENT_SEARCHES = 30
        private const val MAX_SEARCH_ARTISTS = 50
        private const val LINE = '\n'
        private const val TAB = '\t'
        /** 2.1: calm Purple glass. Older stored ids are mapped by AudiofyPalettes.migrateId. */
        const val DEFAULT_THEME = "glass_purple"
        private const val LEGACY_KEY_CLIENT_ID = "spotify_client_id"
        private const val LEGACY_KEY_CLIENT_SECRET = "spotify_client_secret"
    }
}
