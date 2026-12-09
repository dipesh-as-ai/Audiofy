package com.audiofy.app.data.recs

import android.content.Context
import android.util.AtomicFile
import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.playback.RadioCandidate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Songs the endless Explore feed and "View all" lists already showed, kept across app restarts for
 * [TTL_MS] (they used to repeat after every restart). Written atomically, so a crash can't corrupt it.
 */
@Singleton
class ShownSongs @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val file by lazy { AtomicFile(File(context.cacheDir, "shown_songs.json")) }
    private val serializer = MapSerializer(String.serializer(), Long.serializer())

    /** Key ("v:<videoId>", "s:<songKey>", "t:<title|artist>") → when it was shown. */
    private var shown: MutableMap<String, Long>? = null
    private var dirty = false

    @Synchronized
    private fun all(): MutableMap<String, Long> {
        shown?.let { return it }
        val now = System.currentTimeMillis()
        val loaded = runCatching { json.decodeFromString(serializer, String(file.readFully())) }.getOrDefault(emptyMap())
        return loaded.filterValues { now - it < TTL_MS }.toMutableMap().also { shown = it }
    }

    @Synchronized
    fun videoIds(): Set<String> = all().keys.filter { it.startsWith("v:") }.mapTo(HashSet()) { it.substring(2) }

    @Synchronized
    fun songKeys(): Set<String> = all().keys.filter { it.startsWith("s:") }.mapTo(HashSet()) { it.substring(2) }

    @Synchronized
    fun titleKeys(): Set<String> = all().keys.filter { it.startsWith("t:") }.mapTo(HashSet()) { it.substring(2) }

    /** Remembers these songs as shown (call [save] after a page). */
    @Synchronized
    fun add(songs: Collection<RadioCandidate>) {
        if (songs.isEmpty()) return
        val now = System.currentTimeMillis()
        val map = all()
        songs.forEach { c ->
            map["v:${c.videoId}"] = now
            map["s:${RecKeys.songKey(c.title, c.artist)}"] = now
            SongVariants.songKeys(c.title, c.artist).forEach { map["t:$it"] = now }
        }
        if (map.size > MAX_KEYS) {
            map.entries.sortedBy { it.value }.take(map.size - MAX_KEYS).map { it.key }.forEach(map::remove)
        }
        dirty = true
    }

    /** Writes the list if it changed (atomically: a half-written file can't happen). */
    @Synchronized
    fun save() {
        if (!dirty) return
        val map = shown ?: return
        val out = runCatching { file.startWrite() }.getOrNull() ?: return
        runCatching {
            out.write(json.encodeToString(serializer, map).toByteArray())
            file.finishWrite(out)
            dirty = false
        }.onFailure { file.failWrite(out) }
    }

    companion object {
        /** A song shown in the feed stays out of it this long. */
        const val TTL_MS = 3L * 24 * 60 * 60 * 1000
        const val MAX_KEYS = 6_000
    }
}
