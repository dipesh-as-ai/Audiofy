package com.audiofy.app.playback

import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.ListenEventEntity

/**
 * Measures how long each song is actually played (not where the playhead is) and turns every
 * finished session into a [ListenEventEntity]. Pure and clock-injectable so it is unit tested.
 *
 * Driven by PlaybackController: [begin] when a song starts, [tick] from the position ticker,
 * [finish] when playback ends or another song takes over.
 */
class ListenTracker(private val clock: () -> Long = System::currentTimeMillis) {

    private data class Session(
        val trackId: String,
        val videoId: String?,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val wasPreview: Boolean,
        val startedAt: Long,
        var listenedMs: Long = 0L
    )

    private var session: Session? = null
    private var lastTickAt = 0L
    private var lastTickPlaying = false

    val currentTrackId: String? get() = session?.trackId

    /** Starts a new session; returns the event for the song that was playing before, if any. */
    fun begin(
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long,
        wasPreview: Boolean,
        videoId: String?
    ): ListenEventEntity? {
        val previous = finish()
        val now = clock()
        session = Session(trackId, videoId, title, artist, durationMs, wasPreview, startedAt = now)
        lastTickAt = now
        lastTickPlaying = false
        return previous
    }

    /** Adds the time since the last tick when the player was playing during that interval. */
    fun tick(isPlaying: Boolean) {
        val now = clock()
        val s = session
        if (s != null && (isPlaying || lastTickPlaying)) {
            s.listenedMs += (now - lastTickAt).coerceIn(0L, MAX_TICK_GAP_MS)
        }
        lastTickAt = now
        lastTickPlaying = isPlaying
    }

    /** Ends the current session; null when nothing (meaningful) was playing. */
    fun finish(): ListenEventEntity? {
        tick(isPlaying = false)
        val s = session ?: return null
        session = null
        return ListenRules.toEvent(
            trackId = s.trackId, videoId = s.videoId, title = s.title, artist = s.artist,
            startedAt = s.startedAt, listenedMs = s.listenedMs, durationMs = s.durationMs, wasPreview = s.wasPreview
        )
    }

    companion object {
        /** A gap longer than this between ticks (doze, frozen process) is not counted as listening. */
        const val MAX_TICK_GAP_MS = 2_000L
    }
}

/** What counts as a completed listen, a skip, and how to recover a YouTube id from our track ids. */
object ListenRules {
    const val MIN_RECORDED_MS = 2_000L
    const val SKIP_BELOW_MS = 30_000L
    const val COMPLETE_FRACTION = 0.6
    const val COMPLETE_AFTER_MS = 240_000L

    fun isCompleted(listenedMs: Long, durationMs: Long): Boolean =
        listenedMs >= COMPLETE_AFTER_MS || (durationMs > 0 && listenedMs >= durationMs * COMPLETE_FRACTION)

    fun toEvent(
        trackId: String,
        videoId: String?,
        title: String,
        artist: String,
        startedAt: Long,
        listenedMs: Long,
        durationMs: Long,
        wasPreview: Boolean
    ): ListenEventEntity? {
        if (listenedMs < MIN_RECORDED_MS) return null // restored queue, mis-tap: not a signal
        val completed = isCompleted(listenedMs, durationMs)
        return ListenEventEntity(
            trackId = trackId,
            videoId = videoId,
            title = title,
            artist = artist,
            startedAt = startedAt,
            listenedMs = listenedMs,
            durationMs = durationMs,
            completed = completed,
            skipped = !completed && listenedMs < SKIP_BELOW_MS,
            wasPreview = wasPreview
        )
    }

    /** YouTube id from "yt_<id>", "preview_yt_<id>", or a watch / youtu.be URL. */
    fun videoIdFor(trackId: String?, sourceUrl: String?): String? {
        val id = trackId?.removePrefix("preview_")?.removePrefix("st_")
        if (id != null && id.startsWith("yt_")) {
            id.removePrefix("yt_").takeIf { it.length == 11 }?.let { return it }
        }
        return YouTubeAudioResolver.extractVideoId(sourceUrl)
    }
}
