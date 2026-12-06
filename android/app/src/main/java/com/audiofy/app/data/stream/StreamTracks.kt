package com.audiofy.app.data.stream

import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.recs.RecCandidate
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Songs that play straight from the internet without being downloaded.
 *
 * A stream is an ordinary [TrackEntity] with [TrackSource.STREAM], so it can sit in the play queue
 * and in playlists next to downloaded files. Its [TrackEntity.contentUri] is an `audiofy-stream://`
 * link that the player resolves to a real audio URL only when the song is about to play, so a saved
 * queue or playlist never holds an expired link.
 *
 * Ids: `st_` + the id the song gets once downloaded (`yt_<videoId>` or `sp_<spotifyId>`), so a
 * download can replace its stream in place.
 */
object StreamTracks {
    const val SCHEME = "audiofy-stream"
    const val ID_PREFIX = "st_"
    private const val LEGACY_PREVIEW_PREFIX = "preview_"

    /** What the player needs to find the audio. */
    data class StreamInfo(
        val id: String,
        val sourceUrl: String,
        val title: String,
        val artist: String,
        val durationMs: Long
    )

    fun isStream(track: TrackEntity?): Boolean =
        track != null && (track.source == TrackSource.STREAM || track.trackId.startsWith(ID_PREFIX) ||
            track.trackId.startsWith(LEGACY_PREVIEW_PREFIX))

    fun isStreamUri(uri: String?): Boolean = uri != null && uri.startsWith("$SCHEME://")

    /** Stream id for a song: by YouTube video when known, otherwise by its Spotify id. */
    fun streamId(rawId: String, sourceUrl: String?): String {
        val id = rawId.removePrefix(LEGACY_PREVIEW_PREFIX).removePrefix(ID_PREFIX)
        val video = videoIdOf(id, sourceUrl)
        return when {
            video != null -> "${ID_PREFIX}yt_$video"
            id.startsWith("yt_") || id.startsWith("sp_") -> ID_PREFIX + id
            else -> "${ID_PREFIX}sp_$id"
        }
    }

    /** The id the song gets once downloaded (see DownloadProcessor). */
    fun downloadedIdFor(streamId: String): String = streamId.removePrefix(ID_PREFIX)

    /** YouTube video id of a stream or a raw id, if there is one. */
    fun videoIdOf(rawId: String?, sourceUrl: String?): String? {
        val id = rawId?.removePrefix(LEGACY_PREVIEW_PREFIX)?.removePrefix(ID_PREFIX)
        if (id != null && id.startsWith("yt_")) id.removePrefix("yt_").takeIf { it.length == 11 }?.let { return it }
        return YouTubeAudioResolver.extractVideoId(sourceUrl)
    }

    fun build(
        rawId: String,
        title: String,
        artist: String,
        album: String = "",
        coverUrl: String? = null,
        durationMs: Long = 0L,
        sourceUrl: String? = null
    ): TrackEntity {
        val id = streamId(rawId, sourceUrl)
        val video = videoIdOf(id, sourceUrl)
        val src = sourceUrl?.takeIf { it.isNotBlank() } ?: video?.let { "https://music.youtube.com/watch?v=$it" }.orEmpty()
        val uri = toUri(StreamInfo(id, src, title, artist, durationMs))
        return TrackEntity(
            trackId = id,
            spotifyTrackId = null,
            title = title,
            artist = artist,
            album = album.ifBlank { "Streaming" },
            durationMs = durationMs,
            filePath = "",
            contentUri = uri,
            folderName = "Streaming",
            artworkUri = coverUrl?.takeIf { it.isNotBlank() },
            source = TrackSource.STREAM,
            sourceUrl = src.ifBlank { null }
        )
    }

    fun fromPreviewRequest(r: PreviewTrackRequest): TrackEntity =
        build(r.id, r.title, r.artist, r.album.takeUnless { it == "Preview" || it == "Online Preview" }.orEmpty(), r.coverUrl, r.durationMs, r.sourceUrl)

    fun fromRecCandidate(c: RecCandidate): TrackEntity =
        fromVideo(c.videoId, c.title, c.artist, c.thumbnailUrl, c.durationMs)

    fun fromVideo(videoId: String, title: String, artist: String, thumbnailUrl: String, durationMs: Long): TrackEntity =
        build("yt_$videoId", title, artist, "", thumbnailUrl, durationMs, "https://music.youtube.com/watch?v=$videoId")

    fun fromOnlineSearchItem(item: OnlineSearchItem): TrackEntity =
        build(item.id, item.title, item.subtitle, "", item.coverUrl, item.durationMs, item.sourceUrl)

    /**
     * The id a download request needs so the downloaded file gets [downloadedIdFor]:
     * YouTube songs keep "yt_<video>", Spotify songs use the bare Spotify id.
     */
    fun requestIdFor(streamId: String): String =
        downloadedIdFor(streamId).let { if (it.startsWith("sp_")) it.removePrefix("sp_") else it }

    /** Download / share details of a streamed song. */
    fun toPreviewRequest(track: TrackEntity): PreviewTrackRequest {
        val info = parse(track.contentUri)
        return PreviewTrackRequest(
            id = requestIdFor(streamId(track.trackId, track.sourceUrl)),
            title = track.title,
            artist = track.artist,
            album = track.album,
            coverUrl = track.artworkUri.orEmpty(),
            durationMs = track.durationMs,
            sourceUrl = info?.sourceUrl?.ifBlank { null } ?: track.sourceUrl.orEmpty()
        )
    }

    /** Turns a pre-2.1 "preview_…" track (saved queue) into a stream. */
    fun upgradeLegacy(track: TrackEntity): TrackEntity =
        if (track.source == TrackSource.STREAM && isStreamUri(track.contentUri)) track
        else build(
            track.trackId, track.title, track.artist, track.album, track.artworkUri, track.durationMs,
            track.sourceUrl ?: track.filePath.takeIf { it.startsWith("http") && "googlevideo" !in it }
        )

    fun toUri(info: StreamInfo): String =
        "$SCHEME://play?id=${enc(info.id)}&src=${enc(info.sourceUrl)}&t=${enc(info.title)}&a=${enc(info.artist)}&d=${info.durationMs}"

    fun parse(uri: String): StreamInfo? {
        if (!isStreamUri(uri)) return null
        val query = uri.substringAfter('?', "")
        val params = query.split('&').mapNotNull { part ->
            val k = part.substringBefore('=', "")
            if (k.isEmpty()) null else k to dec(part.substringAfter('=', ""))
        }.toMap()
        val id = params["id"]?.takeIf { it.isNotBlank() } ?: return null
        return StreamInfo(
            id = id,
            sourceUrl = params["src"].orEmpty(),
            title = params["t"].orEmpty(),
            artist = params["a"].orEmpty(),
            durationMs = params["d"]?.toLongOrNull() ?: 0L
        )
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
