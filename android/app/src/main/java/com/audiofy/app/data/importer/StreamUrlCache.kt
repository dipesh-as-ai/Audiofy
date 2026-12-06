package com.audiofy.app.data.importer

import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StreamUrlCache @Inject constructor() {

    data class CachedEntry(
        val resolved: YouTubeAudioResolver.ResolvedStream,
        val cachedAtMs: Long = System.currentTimeMillis()
    )

    private val cache = object : LinkedHashMap<String, CachedEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean =
            size > MAX_ENTRIES
    }

    fun put(keys: List<String>, resolved: YouTubeAudioResolver.ResolvedStream) {
        val entry = CachedEntry(resolved)
        synchronized(cache) {
            keys.filter { it.isNotBlank() }.forEach { rawKey ->
                cache[normalizeKey(rawKey)] = entry
            }
        }
    }

    /** Forgets a link that stopped working (expired or refused), so the next play resolves afresh. */
    fun remove(keys: List<String>) {
        synchronized(cache) { keys.filter { it.isNotBlank() }.forEach { cache.remove(normalizeKey(it)) } }
    }

    fun get(keys: List<String>): YouTubeAudioResolver.ResolvedStream? {
        val now = System.currentTimeMillis()
        synchronized(cache) {
            for (rawKey in keys) {
                if (rawKey.isBlank()) continue
                val norm = normalizeKey(rawKey)
                val entry = cache[norm] ?: continue
                if (now - entry.cachedAtMs <= TTL_MS) {
                    return entry.resolved
                } else {
                    cache.remove(norm)
                }
            }
        }
        return null
    }

    companion object {
        private const val MAX_ENTRIES = 80
        private const val TTL_MS = 20 * 60 * 1000L // 20 minutes (well within YouTube stream URL expiry)

        fun buildKeys(
            trackId: String?,
            sourceUrl: String?,
            artist: String,
            title: String
        ): List<String> = buildList {
            if (!trackId.isNullOrBlank()) add("id:$trackId")
            val hasExactYouTubeVideo = !sourceUrl.isNullOrBlank() &&
                YouTubeAudioResolver.isYouTubeUrl(sourceUrl) &&
                !YouTubeAudioResolver.isYouTubePlaylistUrl(sourceUrl)
            if (hasExactYouTubeVideo) {
                add("yt:${YouTubeAudioResolver.normalizeVideoUrl(sourceUrl!!)}")
            }
            if (!hasExactYouTubeVideo && (artist.isNotBlank() || title.isNotBlank())) {
                add("meta:${artist.trim().lowercase(Locale.US)}|${title.trim().lowercase(Locale.US)}")
            }
        }

        private fun normalizeKey(key: String): String = key.trim().lowercase(Locale.US)
    }
}
