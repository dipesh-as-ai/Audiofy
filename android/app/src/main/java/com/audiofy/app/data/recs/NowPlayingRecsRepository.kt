package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.storage.TrackTextHeuristics
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import com.audiofy.app.playback.PlaybackController
import com.audiofy.app.playback.RadioCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject
import javax.inject.Singleton

/** A search result as a suggestion (null when it isn't a single YouTube video). */
internal fun OnlineSearchItem.toRadioCandidate(): RadioCandidate? {
    val id = YouTubeAudioResolver.extractVideoId(sourceUrl)
        ?: this.id.removePrefix("yt_").takeIf { it.length == 11 }
        ?: return null
    return RadioCandidate(
        id, title, subtitle, coverUrl, durationMs,
        official = official, verified = verified, viewCount = viewCount, isShort = isShort, uploadedAt = uploadedAt
    )
}

/**
 * Builds the player's "Other versions" and "Similar songs" rows for whatever is playing.
 *
 * Collected only while the player is on screen; results are kept for the last [CACHE_SIZE] songs so
 * going back and forth costs nothing. Three requests per new song: the song radio plus two searches
 * (YouTube Music songs for official versions, YouTube videos for fan re-uploads).
 */
@Singleton
class NowPlayingRecsRepository @Inject constructor(
    private val playback: PlaybackController,
    private val innerTube: YouTubeMusicInnerTube,
    private val youtube: YouTubeAudioResolver,
    private val preferences: AudiofyPreferences
) {
    private val cache = object : LinkedHashMap<String, NowPlayingRecs>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, NowPlayingRecs>?) = size > CACHE_SIZE
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<NowPlayingRecs> = playback.uiState
        .map { it.currentTrack }
        .distinctUntilChangedBy { it?.trackId }
        .transformLatest { track ->
            if (track == null) {
                emit(NowPlayingRecs())
                return@transformLatest
            }
            synchronized(cache) { cache[track.trackId] }?.let {
                emit(it)
                return@transformLatest
            }
            emit(NowPlayingRecs(seedId = track.trackId, seedTitle = track.title, isLoading = true))
            delay(SETTLE_MS) // skipping through songs shouldn't fire requests for each one
            val recs = runCatching { load(track) }.getOrElse {
                NowPlayingRecs(seedId = track.trackId, seedTitle = track.title)
            }
            if (recs.versions.isNotEmpty() || recs.similar.isNotEmpty()) {
                synchronized(cache) { cache[track.trackId] = recs }
            }
            emit(recs)
        }
        .flowOn(Dispatchers.IO)

    private suspend fun load(track: TrackEntity): NowPlayingRecs = coroutineScope {
        // Re-upload channels ("Slowed Vibes") put the real artist in the title: "XXXTENTACION - Moonlight"
        val (artist, title) = if (SongVariants.isUploaderChannel(track.artist) || TrackTextHeuristics.isUnknownArtist(track.artist)) {
            TrackTextHeuristics.splitArtistTitle(track.title) ?: (track.artist to track.title)
        } else {
            track.artist to track.title
        }
        val songName = TrackTextHeuristics.searchTitle(title)
        val mainArtist = artist.split(',', '&').first().trim().takeUnless { SongVariants.isUploaderChannel(it) }.orEmpty()
        val query = listOf(songName, mainArtist).filter { it.isNotBlank() }.joinToString(" ")

        val officialHits = async { youtube.searchSongs(query, limit = 15).mapNotNull { it.toRadioCandidate() } }
        val fanHits = async { youtube.searchSongs("$query slowed reverb sped up", limit = 15, videos = true).mapNotNull { it.toRadioCandidate() } }
        val videoId = StreamTracks.videoIdOf(track.trackId, track.sourceUrl)
            ?: runCatching { youtube.findVideoId(track.artist, track.title, track.durationMs) }.getOrNull()

        val seed = RecSeed(videoId, track.title, artist)
        val official = officialHits.await()
        // When a re-upload is playing, its radio is more re-uploads: build similar songs from the original
        val radioSeed = if (SongVariants.isReupload(track.title, track.artist)) {
            official.firstOrNull { SongVariants.sameSong(track.title, it.title) && !SongVariants.isReupload(it.title, it.artist) }?.videoId
                ?: videoId
        } else videoId
        val radio = radioSeed?.let { RelatedSongs.of(innerTube, youtube, it) }.orEmpty()
        val notInterested = preferences.notInterestedKeys

        val similar = NowPlayingRecsPicker.similar(seed, radio, notInterested, selected = preferences.taste.value.tasteLanguages)
        val versions = NowPlayingRecsPicker.versions(seed, official + fanHits.await() + radio, notInterested)
        NowPlayingRecs(
            seedId = track.trackId,
            seedTitle = songName,
            versions = versions.map { NowPlayingRecsPicker.toHighlight(it.candidate, it.label) },
            similar = similar.map { NowPlayingRecsPicker.toHighlight(it, "") }
        )
    }

    companion object {
        private const val CACHE_SIZE = 20
        private const val SETTLE_MS = 600L
    }
}
