package com.audiofy.app.data.storage

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.TrackDao
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ScanProgressState(
    val isScanning: Boolean = false,
    val lastScanCount: Int = 0,
    val lastScanTimestamp: Long = 0L
)

@Singleton
class LocalMediaScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val preferences: AudiofyPreferences,
    private val artworkRepairer: ArtworkRepairer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observerRegistered = false
    private var debounceJob: Job? = null

    private val _scanState = MutableStateFlow(ScanProgressState())
    val scanState: StateFlow<ScanProgressState> = _scanState.asStateFlow()

    private val excludedKeywords = listOf(
        "whatsapp audio",
        "whatsapp voice",
        "call recordings",
        "voice recorder",
        "recordings",
        "/notifications/",
        "/ringtones/",
        "/alarms/"
    )

    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(1500)
                scanDeviceStorage()
            }
        }
    }

    fun registerMediaObserver() {
        if (observerRegistered) return
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaObserver
            )
            observerRegistered = true
        }
    }

    suspend fun scanDeviceStorage(): Int = withContext(Dispatchers.IO) {
        _scanState.value = _scanState.value.copy(isScanning = true)
        try {
            val settings = preferences.settings.value
            val minDurationMs = settings.minDurationSeconds * 1000L
            val existingTracks = trackDao.getAllOnce()
            val existingByPath = existingTracks.associateBy { it.filePath }
            val existingByUri = existingTracks.associateBy { it.contentUri }

            val discovered = mutableListOf<TrackEntity>()
            val seenIds = mutableSetOf<String>()

            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.TITLE)
                add(MediaStore.Audio.Media.ARTIST)
                add(MediaStore.Audio.Media.ALBUM)
                add(MediaStore.Audio.Media.ALBUM_ID)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.TRACK)
                add(MediaStore.Audio.Media.DATE_ADDED)
                add(MediaStore.Audio.Media.SIZE)
                add(MediaStore.Audio.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
            }.toTypedArray()

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= ?"
            val selectionArgs = arrayOf(minDurationMs.toString())

            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val durationMs = cursor.getLong(durationCol)
                    val sizeBytes = cursor.getLong(sizeCol)
                    if (durationMs < minDurationMs || sizeBytes < 10_000L) continue

                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val checkPath = (rawPath.ifBlank { relPath }).lowercase()

                    if (settings.excludeWhatsAppAndRecordings &&
                        excludedKeywords.any { checkPath.contains(it) }
                    ) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    ).toString()

                    val filePath = rawPath.ifBlank { contentUri }
                    val existing = existingByPath[filePath] ?: existingByUri[contentUri]

                    val rawTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: File(filePath).nameWithoutExtension
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    // Untagged downloads (WEBM/OPUS) come back as "<unknown>"; recover "Artist - Title" from the name
                    val split = if (TrackTextHeuristics.isUnknownArtist(rawArtist)) {
                        TrackTextHeuristics.splitArtistTitle(rawTitle)
                    } else null
                    val title = split?.second ?: rawTitle
                    val artist = split?.first ?: if (TrackTextHeuristics.isUnknownArtist(rawArtist)) "Unknown Artist" else rawArtist
                    val rawAlbum = cursor.getString(albumCol).orEmpty()
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "Single / Unknown" else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)

                    val parentDir = if (rawPath.isNotBlank()) File(rawPath).parentFile else null
                    val folderPath = parentDir?.absolutePath ?: relPath.trimEnd('/')
                    val folderName = parentDir?.name ?: relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Music" }

                    val isAudiofyFolder = TrackTextHeuristics.isAudiofyPath(checkPath)
                    val isYouTubeFolder = checkPath.contains("youtube singles")
                    val source = existing?.source ?: when {
                        isYouTubeFolder -> TrackSource.YOUTUBE_IMPORT
                        isAudiofyFolder -> TrackSource.SPOTIFY_IMPORT
                        else -> TrackSource.LOCAL_STORAGE
                    }

                    val folderCover = parentDir?.let { dir ->
                        val cover = File(dir, "cover.jpg")
                        if (cover.exists()) Uri.fromFile(cover).toString() else null
                    }
                    val mediaStoreArt = if (albumId > 0L) {
                        "content://media/external/audio/albumart/$albumId"
                    } else null

                    // Downloaded songs share one MediaStore album per playlist, so album art would give
                    // every song in a playlist the same cover. Prefer the file's own embedded picture.
                    val keptArtwork = existing?.artworkUri?.takeIf { uri ->
                        isUsableArtwork(uri) && !(isAudiofyFolder && uri.contains("/albumart/"))
                    }
                    val artworkUri = keptArtwork
                        ?: extractEmbeddedArtwork(mediaId, contentUri)
                        ?: if (isAudiofyFolder) null else (folderCover ?: mediaStoreArt)
                    val trackId = existing?.trackId ?: "ms_$mediaId"
                    seenIds += trackId

                    discovered += TrackEntity(
                        trackId = trackId,
                        spotifyTrackId = existing?.spotifyTrackId,
                        title = if (split != null && TrackTextHeuristics.isUnknownArtist(existing?.artist)) title else existing?.title ?: title,
                        artist = existing?.artist?.takeUnless { TrackTextHeuristics.isUnknownArtist(it) } ?: artist,
                        album = existing?.album ?: album,
                        albumArtist = existing?.albumArtist ?: artist,
                        durationMs = if (durationMs > 0) durationMs else (existing?.durationMs ?: 0L),
                        trackNumber = cursor.getInt(trackCol).let { if (it > 1000) it % 1000 else it },
                        filePath = filePath,
                        contentUri = contentUri,
                        folderPath = folderPath,
                        folderName = folderName,
                        artworkUri = artworkUri,
                        source = source,
                        isFavorite = existing?.isFavorite ?: false,
                        playCount = existing?.playCount ?: 0L,
                        lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                        dateAdded = existing?.dateAdded ?: (cursor.getLong(dateCol) * 1000L),
                        fileSizeBytes = sizeBytes,
                        sourceUrl = existing?.sourceUrl
                    )
                }
            }

            if (discovered.isNotEmpty()) {
                trackDao.upsertTracks(discovered)
            }

            // Prune tracks whose backing file / MediaStore entry vanished
            val staleIds = existingTracks
                .filter { track ->
                    track.trackId !in seenIds && !existsOnDevice(context.contentResolver, track)
                }
                .map { it.trackId }
            if (staleIds.isNotEmpty()) {
                trackDao.deleteTracksByIds(staleIds)
            }

            _scanState.value = ScanProgressState(
                isScanning = false,
                lastScanCount = discovered.size,
                lastScanTimestamp = System.currentTimeMillis()
            )
            // Fetch covers online for downloaded songs that still have none (e.g. after a reinstall)
            scope.launch { runCatching { artworkRepairer.repairMissing() } }
            discovered.size
        } catch (_: SecurityException) {
            _scanState.value = _scanState.value.copy(isScanning = false)
            0
        } catch (_: Exception) {
            _scanState.value = _scanState.value.copy(isScanning = false)
            0
        }
    }

    /** A file:// cover cached in app storage disappears on uninstall; treat a missing one as absent. */
    private fun isUsableArtwork(uri: String): Boolean {
        if (uri.isBlank()) return false
        if (!uri.startsWith("file:")) return true
        return Uri.parse(uri).path?.let { File(it).exists() } == true
    }

    /**
     * Copies the audio file's own embedded cover into app storage once. A ".none" marker
     * records files without one so later scans don't reopen them.
     */
    private fun extractEmbeddedArtwork(mediaId: Long, contentUri: String): String? {
        val dir = File(context.filesDir, "artworks").apply { mkdirs() }
        val out = File(dir, "emb_$mediaId.jpg")
        if (out.exists() && out.length() > 256L) return Uri.fromFile(out).toString()
        val none = File(dir, "emb_$mediaId.none")
        if (none.exists()) return null
        val bytes = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(contentUri))
                retriever.embeddedPicture
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        return if (bytes != null && bytes.size > 256) {
            runCatching { out.writeBytes(bytes) }.getOrNull()?.let { Uri.fromFile(out).toString() }
        } else {
            runCatching { none.createNewFile() }
            null
        }
    }

    private fun existsOnDevice(resolver: ContentResolver, track: TrackEntity): Boolean {
        if (track.filePath.startsWith("/") && File(track.filePath).exists()) {
            return true
        }
        return runCatching {
            val uri = Uri.parse(track.contentUri)
            resolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }
}
